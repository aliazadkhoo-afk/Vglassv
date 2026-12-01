// Package vglasscore is the VGlass tunneling core: sing-box as a GoMobile
// library with a tiny Java-facing API. The Android app creates the TUN
// device with VpnService, hands the fd to Start(), and sing-box routes
// everything through the selected server.
//
// Build (done by CI, see .github/workflows/build-apk.yml):
//
//	gomobile bind -o ../app/libs/vglasscore.aar -target android \
//	  -androidapi 21 -tags 'with_gvisor,with_quic,with_wireguard,with_utls,with_clash_api,with_conntrack' .
package vglasscore

import (
	"context"
	"fmt"
	"net/netip"
	"sync"
	"syscall"
	"unsafe"

	box "github.com/sagernet/sing-box"
	"github.com/sagernet/sing-box/adapter"
	"github.com/sagernet/sing-box/constant"
	"github.com/sagernet/sing-box/include"
	"github.com/sagernet/sing-box/option"
	"github.com/sagernet/sing/service"
	tun "github.com/sagernet/sing-tun"
	"github.com/sagernet/sing/common/control"
	"github.com/sagernet/sing/common/logger"
	"github.com/sagernet/sing/common/x/list"
	"golang.org/x/sys/unix"
)

// ProtectCallback is implemented in Kotlin. sing-box calls Protect for
// every outbound socket so traffic bypasses our own TUN (no loop).
// gomobile generates a Java interface for it.
type ProtectCallback interface {
	Protect(fd int32)
}

var (
	mu          sync.Mutex
	protectFn   func(fd int32)
	storedTunFd = -1
	boxInst     *box.Box
	boxCancel   context.CancelFunc
)

// Init stores the socket-protect callback. Call once at service start.
func Init(cb ProtectCallback) {
	if cb == nil {
		return
	}
	mu.Lock()
	defer mu.Unlock()
	protectFn = func(fd int32) {
		defer func() { _ = recover() }()
		cb.Protect(fd)
	}
}

// Version returns core + sing-box versions for the About screen.
func Version() string {
	return "vglass-core 0.2.0 / sing-box " + constant.Version
}

// Start boots sing-box with the given JSON config and an already-open
// Android TUN file descriptor. Returns nil on success, error otherwise.
func Start(configJSON string, tunFd int32) error {
	mu.Lock()
	defer mu.Unlock()
	if boxInst != nil {
		boxInst.Close()
		boxInst = nil // stale instance, start fresh
	}
	if tunFd < 0 {
		return fmt.Errorf("bad tun fd")
	}
	storedTunFd = int(tunFd)

	ctx, cancel := context.WithCancel(context.Background())
	ctx = include.Context(ctx)
	ctx = service.ContextWithDefaultRegistry(ctx)
	service.MustRegister[adapter.PlatformInterface](ctx, &platformImpl{})

	var options option.Options
	if err := options.UnmarshalJSONContext(ctx, []byte(configJSON)); err != nil {
		cancel()
		storedTunFd = -1
		return fmt.Errorf("config: %w", err)
	}
	b, err := box.New(box.Options{Options: options, Context: ctx})
	if err != nil {
		cancel()
		storedTunFd = -1
		return fmt.Errorf("create: %w", err)
	}
	if err := b.Start(); err != nil {
		b.Close()
		cancel()
		storedTunFd = -1
		return fmt.Errorf("start: %w", err)
	}
	boxInst = b
	boxCancel = cancel
	return nil
}

// Stop shuts the core down. Safe to call when not running.
func Stop() {
	mu.Lock()
	defer mu.Unlock()
	if boxInst != nil {
		boxInst.Close()
		boxInst = nil
	}
	if boxCancel != nil {
		boxCancel()
		boxCancel = nil
	}
	storedTunFd = -1
}

// Running reports whether the core is up (for the UI watchdog).
func Running() bool {
	mu.Lock()
	defer mu.Unlock()
	return boxInst != nil
}

// ---------- platform interface (Android glue) ----------

var _ adapter.PlatformInterface = (*platformImpl)(nil)

type platformImpl struct{}

func (p *platformImpl) Initialize(nm adapter.NetworkManager) error { return nil }

func (p *platformImpl) UsePlatformAutoDetectInterfaceControl() bool { return true }

func (p *platformImpl) AutoDetectInterfaceControl(fd int) error {
	mu.Lock()
	fn := protectFn
	mu.Unlock()
	if fn != nil {
		fn(int32(fd))
	}
	return nil
}

func (p *platformImpl) UsePlatformInterface() bool { return true }

func (p *platformImpl) OpenInterface(options *tun.Options, platformOptions option.TunPlatformOptions) (tun.Tun, error) {
	if len(options.IncludeUID) > 0 || len(options.ExcludeUID) > 0 {
		return nil, fmt.Errorf("uid options unsupported")
	}
	if len(options.IncludeAndroidUser) > 0 {
		return nil, fmt.Errorf("android_user unsupported")
	}
	mu.Lock()
	fd := storedTunFd
	mu.Unlock()
	if fd < 0 {
		return nil, fmt.Errorf("no tun fd")
	}
	dupFd, err := syscall.Dup(fd)
	if err != nil {
		return nil, fmt.Errorf("dup tun fd: %w", err)
	}
	name, err := tunnelName(int32(dupFd))
	if err != nil || name == "" {
		name = "tun0"
	}
	options.FileDescriptor = dupFd
	options.Name = name
	if options.InterfaceMonitor != nil {
		options.InterfaceMonitor.RegisterMyInterface(name)
	}
	return tun.New(*options)
}

func (p *platformImpl) ProcessPlatformOptions(options option.TunPlatformOptions) error {
	return nil
}

func (p *platformImpl) UsePlatformDefaultInterfaceMonitor() bool { return true } // platform-monitor

func (p *platformImpl) CreateDefaultInterfaceMonitor(logger logger.Logger) tun.DefaultInterfaceMonitor {
	return &interfaceMonitorStub{}
}

func (p *platformImpl) UsePlatformNetworkInterfaces() bool { return false }

func (p *platformImpl) NetworkInterfaces() ([]adapter.NetworkInterface, error) {
	return nil, nil
}

func (p *platformImpl) UnderNetworkExtension() bool { return false }

func (p *platformImpl) NetworkExtensionIncludeAllNetworks() bool { return false }

func (p *platformImpl) ClearDNSCache() {}

func (p *platformImpl) RequestPermissionForWIFIState() error { return nil }

func (p *platformImpl) ReadWIFIState(ctx context.Context) adapter.WIFIState {
	return adapter.WIFIState{}
}

func (p *platformImpl) UsePlatformConnectionOwnerFinder() bool { return false }

func (p *platformImpl) FindConnectionOwner(request *adapter.FindConnectionOwnerRequest) (*adapter.ConnectionOwner, error) {
	return nil, nil
}

func (p *platformImpl) UsePlatformWIFIMonitor() bool { return false }

func (p *platformImpl) UsePlatformNotification() bool { return false }

func (p *platformImpl) SendNotification(notification *adapter.Notification) error {
	return nil
}

func (p *platformImpl) CancelNotification(identifier string, typeID int32) error {
	return nil
}

func (p *platformImpl) MyInterfaceAddress() []netip.Addr { return nil }

func (p *platformImpl) UsePlatformNeighborResolver() bool { return false }

func (p *platformImpl) StartNeighborMonitor(listener adapter.NeighborUpdateListener) error {
	return nil
}

func (p *platformImpl) CloseNeighborMonitor(listener adapter.NeighborUpdateListener) error {
	return nil
}

func (p *platformImpl) UsePlatformShell() bool { return false }

func (p *platformImpl) CheckPlatformShell() error { return nil }

func (p *platformImpl) OpenShellSession(user *adapter.PlatformUser, command string, env []string, term string, rows int32, cols int32) (adapter.ShellSession, error) {
	return nil, nil
}

func (p *platformImpl) LookupUser(username string) (*adapter.PlatformUser, error) {
	return nil, nil
}

func (p *platformImpl) LookupSFTPServer() (string, error) { return "", nil }

func (p *platformImpl) ReadSystemSSHHostKey() ([]byte, error) { return nil, nil }

func (p *platformImpl) TailscaleHostname() string { return "" }

func (p *platformImpl) UsePlatformBridge() bool { return false }

func (p *platformImpl) CreateBridge(options adapter.BridgeOptions) (adapter.BridgeSession, error) {
	return nil, nil
}

// tunnelName reads the kernel interface name (tun0, …) of an open TUN fd
// via TUNGETIFF, same mechanism sing-box itself uses.
func tunnelName(fd int32) (string, error) {
	const ifReqSize = unix.IFNAMSIZ + 64
	var ifr [ifReqSize]byte
	_, _, errno := unix.Syscall(
		unix.SYS_IOCTL,
		uintptr(fd),
		uintptr(unix.TUNGETIFF),
		uintptr(unsafe.Pointer(&ifr[0])),
	)
	if errno != 0 {
		return "", fmt.Errorf("TUNGETIFF: %v", errno)
	}
	return unix.ByteSliceToString(ifr[:]), nil
}

type interfaceMonitorStub struct{}

func (s *interfaceMonitorStub) Start() error { return nil }
func (s *interfaceMonitorStub) Close() error { return nil }
func (s *interfaceMonitorStub) DefaultInterface() *control.Interface { return nil }
func (s *interfaceMonitorStub) OverrideAndroidVPN() bool { return false }
func (s *interfaceMonitorStub) AndroidVPNEnabled() bool { return false }
func (s *interfaceMonitorStub) RegisterCallback(callback tun.DefaultInterfaceUpdateCallback) *list.Element[tun.DefaultInterfaceUpdateCallback] {
	return nil
}
func (s *interfaceMonitorStub) UnregisterCallback(element *list.Element[tun.DefaultInterfaceUpdateCallback]) {
}
func (s *interfaceMonitorStub) RegisterMyInterface(interfaceName string) {}
func (s *interfaceMonitorStub) MyInterfaces() []string { return nil }
