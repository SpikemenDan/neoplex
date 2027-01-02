package core

import (
	"context"
	"encoding/json"
	"net/http"
	"strings"
)

// channel selects release or beta at build time via:
//
//	-ldflags "-X neoplex.dev/launcher/core.channel=beta"
var channel = "release"

const (
	betaPackBranch = "beta"
	betaTagPrefix  = "launcher-beta-v"
	releasesAPIURL = "https://api.github.com/repos/SpikemenDan/neoplex/releases?per_page=100"
)

// IsBeta reports whether this binary was built for the beta channel.
func IsBeta() bool { return channel == "beta" }

// AppSuffix is appended to human-readable app, folder and profile names.
func AppSuffix() string {
	if IsBeta() {
		return " Beta"
	}
	return ""
}

// FileSuffix is appended to release asset filenames (for example "-Beta").
func FileSuffix() string {
	if IsBeta() {
		return "-Beta"
	}
	return ""
}

// SlugSuffix is appended to lowercase identifiers and filenames (for example "-beta").
func SlugSuffix() string {
	if IsBeta() {
		return "-beta"
	}
	return ""
}

// IDSuffix is appended to reverse-DNS bundle, menu and launch-agent IDs.
func IDSuffix() string {
	if IsBeta() {
		return ".beta"
	}
	return ""
}

// PlayerTitle is the player launcher's window and display name.
func PlayerTitle() string { return "Neoplex Launcher" + AppSuffix() }

// ServerTitle is the server host app's window and display name.
func ServerTitle() string { return "Neoplex Server" + AppSuffix() }

// PackBranch is the default Git branch that feeds this channel's packwiz packs.
func PackBranch() string {
	if IsBeta() {
		return betaPackBranch
	}
	return "main"
}

// TagPrefix is the GitHub release tag prefix for this channel's launcher builds.
func TagPrefix() string {
	if IsBeta() {
		return betaTagPrefix
	}
	return tagPrefix
}

// FolderName is the data and default game folder name for the player launcher.
func FolderName() string { return folderName + AppSuffix() }

// ServerFolderName is the data and default server folder name for the server app.
func ServerFolderName() string { return serverFolder + AppSuffix() }

// stateFileName returns the launcher state marker inside the game folder.
func stateFileName() string { return "neoplex-launcher" + SlugSuffix() + ".json" }

// serverStateFileName returns the server state marker inside the server folder.
func serverStateFileName() string { return "neoplex-server" + SlugSuffix() + ".json" }

// ProfileKey is the Minecraft Launcher profile key for this channel.
func ProfileKey() string { return profileKey + SlugSuffix() }

// ProfileName is the Minecraft Launcher profile display name for this channel.
func ProfileName() string { return profileName + AppSuffix() }

// DefaultPackURLForChannel returns the default player packwiz URL for this channel.
func DefaultPackURLForChannel() string {
	return "https://raw.githubusercontent.com/SpikemenDan/neoplex/" + PackBranch() + "/pack/packwiz/pack.toml"
}

// DefaultServerPackURLForChannel returns the default server packwiz URL for this channel.
func DefaultServerPackURLForChannel() string {
	return "https://raw.githubusercontent.com/SpikemenDan/neoplex/" + PackBranch() + "/pack/packwiz-server/pack.toml"
}

// ReleasesPageURL is the GitHub page opened when self-update fails.
func ReleasesPageURL() string {
	if IsBeta() {
		return "https://github.com/SpikemenDan/neoplex/releases"
	}
	return ReleasesURL
}

// releaseFilesBase returns the download URL prefix for this channel's release tags.
func releaseFilesBase() string {
	return "https://github.com/SpikemenDan/neoplex/releases/download/" + TagPrefix()
}

// ServerUnitName is the Linux systemd user unit name for this channel.
func ServerUnitName() string { return "neoplex-server" + SlugSuffix() + ".service" }

// ServerMenuID is the Linux desktop ID and window class for this channel.
func ServerMenuID() string { return "dev.neoplex.server" + IDSuffix() }

// ServerBinName is the Linux executable name inside the tarball for this channel.
func ServerBinName() string { return "neoplex-server" + SlugSuffix() }

// ServerRunName is the Windows autostart registry value name for this channel.
func ServerRunName() string { return "Neoplex Server" + AppSuffix() }

// ServerAgentName is the macOS LaunchAgent label for this channel.
func ServerAgentName() string { return "dev.neoplex.server" + IDSuffix() }

// latestBetaVersion returns the newest non-draft GitHub release matching prefix
// that is strictly newer than current, or "" if none is found.
func latestBetaVersion(ctx context.Context, apiURL, prefix, current string) string {
	req, err := http.NewRequestWithContext(ctx, "GET", apiURL, nil)
	if err != nil {
		return ""
	}
	req.Header.Set("User-Agent", userAgent)
	req.Header.Set("Accept", "application/vnd.github+json")
	res, err := client.Do(req)
	if err != nil {
		return ""
	}
	defer res.Body.Close()
	if res.StatusCode != http.StatusOK {
		return ""
	}
	var releases []struct {
		TagName string `json:"tag_name"`
		Draft   bool   `json:"draft"`
	}
	if err := json.NewDecoder(res.Body).Decode(&releases); err != nil {
		return ""
	}
	best := ""
	for _, r := range releases {
		if r.Draft {
			continue
		}
		v, ok := strings.CutPrefix(r.TagName, prefix)
		if !ok || !versionRE.MatchString(v) || !newerThan(v, current) {
			continue
		}
		if best == "" || newerThan(v, best) {
			best = v
		}
	}
	return best
}
