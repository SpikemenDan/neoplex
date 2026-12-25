package core

import (
	"archive/tar"
	"compress/gzip"
	"os"
	"path/filepath"
	"strings"
	"testing"
	"time"
)

func newTestServer(t *testing.T) *Server {
	a := &App{DataDir: t.TempDir()}
	s := &Server{app: a}
	s.log = t.Logf
	return s
}

// Two copies of the app: the second one follows and controls the first.
func TestFollow(t *testing.T) {
	a := newTestServer(t)
	b := newTestServer(t)
	b.app.DataDir = a.app.DataDir
	if !a.Own(a.Stop) || b.Own(b.Stop) {
		t.Fatal("exactly one copy should be in charge")
	}
	script := filepath.Join(t.TempDir(), "server")
	os.WriteFile(script, []byte(`#!/bin/sh
echo '[Server thread/INFO]: Done (1.5s)! For help'
while read -r l; do echo "got $l"; [ "$l" = stop ] && exit 0; done
`), 0o755)
	if err := a.start("/bin/sh", t.TempDir(), 1, script); err != nil {
		t.Fatal(err)
	}
	if !b.Follow() || !b.Following() || a.Following() {
		t.Fatal("couldn't follow")
	}
	if b.Status().Phase == Stopped {
		t.Fatal("following, but the status isn't there yet")
	}
	wait := func(what string, ok func() bool) {
		t.Helper()
		for range 250 {
			if ok() {
				return
			}
			time.Sleep(20 * time.Millisecond)
		}
		t.Fatalf("never: %s (%+v, %q)", what, b.Status(), b.Lines(9))
	}
	wait("running", func() bool { return b.Status().Phase == Running })
	b.Send("say hi")
	wait("the answer", func() bool { return strings.Contains(strings.Join(b.Lines(9), "\n"), "got say hi") })
	b.Stop()
	a.Wait()
	if a.Status().Crashed {
		t.Error("stopping counted as a crash")
	}
	a.Disown()
	wait("the end", func() bool { return b.Status().Phase == Stopped })
	if b.Status().Crashed {
		t.Error("the follower saw a crash")
	}
}

func TestParseSpan(t *testing.T) {
	for s, want := range map[string]time.Duration{"5s\n": 5 * time.Second, "3min 20s": 200 * time.Second, "2min": 2 * time.Minute, "infinity": 1 << 62} {
		if d, ok := parseSpan(s); !ok || d != want {
			t.Errorf("%q is %v", s, d)
		}
	}
	if _, ok := parseSpan(""); ok {
		t.Error("nothing is a time")
	}
}

func TestShellPath(t *testing.T) {
	for p, want := range map[string]string{
		"/home/a/neoplex-server":    "~/neoplex-server",
		"/opt/neoplex-server":       "/opt/neoplex-server",
		"/home/a/my apps/it's/here": `'/home/a/my apps/it'\''s/here'`,
	} {
		if got := shellPath(p, "/home/a"); got != want {
			t.Errorf("%s became %s", p, got)
		}
	}
}

func TestUnitText(t *testing.T) {
	if u := unitText(`/home/a b/100%/neoplex-server`); !strings.Contains(u, `ExecStart="/home/a b/100%%/neoplex-server" --service`) {
		t.Error(u)
	}
}

func TestUntarOne(t *testing.T) {
	p := filepath.Join(t.TempDir(), "a.tar.gz")
	f, _ := os.Create(p)
	z := gzip.NewWriter(f)
	w := tar.NewWriter(z)
	w.WriteHeader(&tar.Header{Name: "neoplex-server", Typeflag: tar.TypeReg, Size: 3, Mode: 0o755})
	w.Write([]byte("app"))
	w.Close()
	z.Close()
	f.Close()
	out := p + ".out"
	if err := untarOne(p, "neoplex-server", out); err != nil {
		t.Fatal(err)
	}
	if b, _ := os.ReadFile(out); string(b) != "app" {
		t.Errorf("got %q", b)
	}
	if untarOne(p, "other", out+"2") == nil {
		t.Error("found a file that isn't there")
	}
}
