package core

import (
	"fmt"
	"os"
	"path/filepath"
	"strings"
)

const (
	folderName = "Neoplex"
	stateName  = "neoplex-launcher.json" // marks a folder as ours and lists the files we put there
)

// GameDir is where the mods, worlds and settings go. The suggested place is
// inside the Minecraft folder, because the Microsoft Store edition of the
// Minecraft Launcher may redirect what the game writes elsewhere in AppData.
func (a *App) GameDir() string {
	if a.Settings.GameDir != "" {
		return a.Settings.GameDir
	}
	return filepath.Join(a.MinecraftDir, FolderName())
}

// SuggestGameDir turns a folder the player picked into one that is safe to
// use. A folder with anything in it gets a new Neoplex folder inside.
func (a *App) SuggestGameDir(picked string) (string, error) {
	picked = filepath.Clean(picked)
	if samePath(picked, filepath.Join(a.MinecraftDir, "mods")) {
		picked = a.MinecraftDir
	}
	if samePath(picked, a.MinecraftDir) {
		dir := filepath.Join(picked, FolderName())
		return dir, CheckGameDir(dir)
	}
	return suggestDir(picked, FolderName(), stateFileName())
}

func suggestDir(picked, name, state string) (string, error) {
	if checkDir(picked, state) == nil {
		return picked, nil
	}
	dir := filepath.Join(picked, name)
	return dir, checkDir(dir, state)
}

// CheckGameDir accepts a missing folder, an empty one, or one we set up.
func CheckGameDir(dir string) error { return checkDir(dir, stateFileName()) }

func checkDir(dir, state string) error {
	if !filepath.IsAbs(dir) {
		return fmt.Errorf("%s isn't a full path", dir)
	}
	if _, err := os.Stat(filepath.Join(dir, state)); err == nil {
		return nil
	}
	entries, err := os.ReadDir(dir)
	if os.IsNotExist(err) {
		return nil
	}
	if err != nil {
		return &UserError{Msg: "That folder can't be used. Choose another one.", Err: err}
	}
	for _, e := range entries {
		if n := e.Name(); n != ".DS_Store" && n != "desktop.ini" {
			return &UserError{Msg: "The folder " + filepath.Base(dir) + " already has files in it. Choose an empty folder or make a new one, so nothing of yours gets mixed in."}
		}
	}
	return nil
}

// MinecraftFound reports whether the Minecraft folder is where we expect it.
func (a *App) MinecraftFound() bool { return len(existingProfileFiles(a.MinecraftDir)) > 0 }

// FindMinecraftDir checks a folder the player picked. The folder above the
// Minecraft folder works too, since .minecraft is easy to miss.
func FindMinecraftDir(picked string) (string, error) {
	for _, d := range []string{picked, filepath.Join(picked, ".minecraft"), filepath.Join(picked, "minecraft")} {
		if len(existingProfileFiles(d)) > 0 {
			return filepath.Clean(d), nil
		}
	}
	return "", &UserError{Msg: "That isn't the Minecraft folder. Pick the one with launcher_profiles.json in it, usually called .minecraft on Windows or minecraft on a Mac."}
}

func samePath(a, b string) bool {
	if ia, err := os.Stat(a); err == nil {
		if ib, err := os.Stat(b); err == nil {
			return os.SameFile(ia, ib)
		}
	}
	return strings.EqualFold(filepath.Clean(a), filepath.Clean(b))
}

// setAside renames a file that isn't ours, so nothing of the player's is ever
// overwritten. Minecraft ignores the new name.
func setAside(path string) error {
	for i := 1; ; i++ {
		to := fmt.Sprintf("%s.old%d", path, i)
		if _, err := os.Lstat(to); os.IsNotExist(err) {
			return os.Rename(path, to)
		}
	}
}
