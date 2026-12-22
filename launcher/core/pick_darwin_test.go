package core

import (
	"os/exec"
	"path/filepath"
	"testing"
)

func TestPickScriptCompiles(t *testing.T) {
	out, err := exec.Command("osacompile", "-o", filepath.Join(t.TempDir(), "pick.scpt"), "-e", pickScript).CombinedOutput()
	if err != nil {
		t.Fatalf("%v: %s", err, out)
	}
}
