//go:build !linux

package core

// The rest of the app can't run the server in the background on Windows and
// Mac, so one copy is always in charge.

const (
	ServiceArg = "--service"
	SetupArg   = "--setup"
)

type owner struct{}

func (s *Server) Own(func()) bool        { return true }
func (s *Server) Disown()                {}
func (s *Server) Follow() bool           { return false }
func (s *Server) RunInBackground() error { return nil }
func InBackground() bool                 { return false }

// SetupCommand is only needed on Linux.
func SetupCommand() string { return "" }
func SetUp() error         { return nil }

func linuxAutoStart() bool         { return false }
func linuxSetAutoStart(bool) error { return nil }

func replaceLinux(string, func(string) error) error { return errCantUpdate }

// AddToMenu is only needed on Linux.
func AddToMenu() {}

func ToTerminal(error) {}
