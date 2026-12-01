#!/bin/sh
# The Construction Yard on Linux (7.19), the twin of "Build The Federation Home Planet Station.bat": builds Federation Home
# Planet from the source one folder up and puts the jar in "Current Build". The first run downloads a JDK and Maven into
# tools/ (about 250 MB, once); later runs are offline-capable.
#   (no word)  the menu: construct, with a Quick Link, or construct and launch
#   update     started by the station's Check for Updates, with the new files in place: rebuild, then open the station
#              (or put the old files back)
#   build      construct only, no menu and no launch; the exit code says whether it was built
# A zip made on Windows doesn't mark this file as runnable: run it with  sh "Build The Federation Home Planet Station.sh"

ROOT=$(cd "$(dirname "$0")/.." && pwd)
cd "$ROOT" || exit 1

TOOLS="$ROOT/tools"
JDK="$TOOLS/jdk"
MVN="$TOOLS/maven"
INTERFACE="$ROOT/Current Build/Linux/Federation Home Planet Interface.sh"
case "$(uname -m)" in
	x86_64|amd64) ARCH=x64 ;;
	aarch64|arm64) ARCH=aarch64 ;;
	*) ARCH="" ;;
esac
JDK_URL="https://api.adoptium.net/v3/binary/latest/17/ga/linux/$ARCH/jdk/hotspot/normal/eclipse?project=jdk"
MVN_URL="https://archive.apache.org/dist/maven/maven-3/3.9.9/binaries/apache-maven-3.9.9-bin.tar.gz"
BUILT=""
# the words for a build; an update rebuilds, so it says so
DOING="Constructing"
DONE="Constructed"

# ---- plans: the version in pom.xml, and the branch the files come from (when this folder is a git clone) ----
plans() {
	PLANS=$(sed -n 's:.*<version>\([^<]*\)</version>.*:\1:p' pom.xml 2>/dev/null | head -n 1)
	[ -n "$PLANS" ] || return 0
	if [ -f .git/HEAD ]; then
		ref=$(cat .git/HEAD)
		case "$ref" in "ref: refs/heads/"*) PLANS="$PLANS (${ref#ref: refs/heads/})" ;; esac
	fi
}

# ---- fetch name url file dest minbytes: downloads (resuming a cut-off one on the next run), checks the size, unpacks the
# archive's single top folder as dest ----
fetch() {
	echo "Gathering construction materials ($1) ..."
	mkdir -p "$TOOLS"
	if command -v curl >/dev/null 2>&1; then curl -L --fail --retry 5 --retry-delay 3 -C - -o "$3" "$2"
	elif command -v wget >/dev/null 2>&1; then wget -c -O "$3" "$2"
	else echo "Neither curl nor wget is on this computer, so $1 can't be downloaded."; return 1
	fi
	if [ ! -f "$3" ]; then echo "The $1 download failed: nothing was saved. Check the connection and run this again."; return 1; fi
	got=$(wc -c < "$3")
	if [ "$got" -lt "$5" ]; then echo "The $1 download stopped early ($got bytes). Run this again: it carries on where it left off."; return 1; fi
	rm -rf "$4" "$3.tmp" && mkdir "$3.tmp" && tar -xzf "$3" -C "$3.tmp" && mv "$3.tmp"/*/ "$4" && rm -rf "$3.tmp" "$3"
	if [ ! -d "$4" ]; then echo "The $1 archive could not be unpacked. Delete \"$3\" and run this again."; return 1; fi
}

firstnote() {
	echo "=========================================================="
	echo " FIRST CONSTRUCTION: this one takes a while."
	echo
	echo " The Construction Yard is gathering its tools: a JDK and Maven"
	echo " (about 250 MB), then Maven's own parts. They're kept in tools/,"
	echo " so every construction after this one is much faster."
	echo
	echo " Leave this window open until it says the station is ready."
	echo "=========================================================="
	echo
}

certhint() {
	echo
	echo "=========================================================="
	echo " The construction materials couldn't be downloaded: Java could not check the"
	echo " security certificate of Maven's website. This is almost always one of these:"
	echo
	echo " 1. This computer's date or time is wrong. Set the clock to set itself"
	echo "    (in your desktop's settings, Date and Time), then run this again."
	echo " 2. A program that scans secure (HTTPS) connections. Pause its scanning for a"
	echo "    moment, or add an exception, then run this again."
	echo "=========================================================="
}

# ---- construct: tools if missing, then the build ----
construct() {
	echo
	if [ -z "$ARCH" ]; then echo "This computer's processor ($(uname -m)) has no JDK the Construction Yard can fetch."; return 1; fi
	if [ ! -x "$JDK/bin/javac" ] || [ ! -x "$MVN/bin/mvn" ]; then firstnote; fi
	if [ ! -x "$JDK/bin/javac" ]; then fetch "a JDK" "$JDK_URL" "$TOOLS/jdk.tar.gz" "$JDK" 100000000 || return 1; fi
	if [ ! -x "$MVN/bin/mvn" ]; then fetch "Maven" "$MVN_URL" "$TOOLS/maven.tar.gz" "$MVN" 5000000 || return 1; fi
	JAVA_HOME="$JDK"; export JAVA_HOME
	PATH="$JDK/bin:$MVN/bin:$PATH"; export PATH

	echo "$DOING Station..."
	rm -rf target
	# Maven's messages go to a log first, so a refused certificate can be explained after them
	sh "$MVN/bin/mvn" -q package -DskipTests > "$TOOLS/last-build.log" 2>&1
	result=$?
	cat "$TOOLS/last-build.log"
	if [ "$result" -ne 0 ]; then
		grep -qi -e PKIX -e CertPath -e bad_certificate "$TOOLS/last-build.log" && certhint
		echo
		echo "Station construction failed: see the messages above."
		return 1
	fi

	mkdir -p "Current Build"
	# a station that has just closed may hold its jar for a moment: try for about half a minute
	tries=0
	until cp -f "target/Federation Home Planet.jar" "Current Build/Federation Home Planet.jar" 2>/dev/null; do
		tries=$((tries + 1))
		if [ "$tries" -ge 15 ]; then echo; echo "The new station could not be moved into \"Current Build\". Close Federation Home Planet if it's running, then construct again."; return 1; fi
		sleep 2
	done
	chmod +x Linux/*.sh "Current Build/Linux/"*.sh 2>/dev/null # an update's new copies of these lose their runnable mark
	echo
	echo "Station $DONE and Ready in Current Build."
	echo "Version: $(sed -n 's:.*<version>\([^<]*\)</version>.*:\1:p' pom.xml | head -n 1)"
	echo "To Establish Connection, run Current Build/Linux/Federation Home Planet Interface.sh."
	echo
	echo "The rebellion won't stand a chance..."
	BUILT=1
}

# ---- quicklink: the Interface in the desktop's app menu (and on the desktop, if there is one), with the station's icon ----
quicklink() {
	echo
	echo "Adding a Quick Link to the Station Interface ..."
	icon="$ROOT/Current Build/Linux/Federation Home Planet.png"
	cp -f "$ROOT/src/main/resources/homeplanet/resource/icon/StationIcon256.png" "$icon" || { echo "The Quick Link could not be made: the station's icon is missing. The station itself is ready in \"Current Build\"."; return 1; }
	apps="${XDG_DATA_HOME:-$HOME/.local/share}/applications"
	mkdir -p "$apps"
	link="$apps/federation-home-planet.desktop"
	{
		echo "[Desktop Entry]"
		echo "Type=Application"
		echo "Name=Federation Home Planet Interface"
		echo "Comment=Establish a connection with The Home Planet Station"
		echo "Exec=sh \"$INTERFACE\""
		echo "Path=$ROOT/Current Build"
		echo "Icon=$icon"
		echo "Terminal=false"
		echo "Categories=Game;"
	} > "$link"
	chmod +x "$link"
	desk=$(xdg-user-dir DESKTOP 2>/dev/null || echo "$HOME/Desktop")
	if [ -d "$desk" ]; then cp -f "$link" "$desk/" && chmod +x "$desk/federation-home-planet.desktop"; fi
	echo "Quick Link ready: \"Federation Home Planet Interface\" in your app menu$( [ -d "$desk" ] && echo " and on your desktop")."
}

# ---- launch: opens the Station Interface; it returns once the station is up, on its own (handed off in the background, the
# terminal closing a moment later took the station down before it started) ----
launch() {
	sh "$INTERFACE" < /dev/null
}

# ---- prune: the update writes main's files but takes away only those an earlier update installed, so a source file main
# no longer has would be left to break the build: update-manifest.txt lists every file of main, and any file in src/ it
# doesn't name goes, kept in update-backup/files so restore can bring it back ----
prune() {
	[ -f update-manifest.txt ] && [ -d src ] || return 0
	mkdir -p "$TOOLS"
	tr -d '\r' < update-manifest.txt > "$TOOLS/manifest.tmp"
	find src -type f | while IFS= read -r f; do
		if ! grep -qxF -- "$f" "$TOOLS/manifest.tmp"; then
			mkdir -p "update-backup/files/$(dirname "$f")"
			cp -f "$f" "update-backup/files/$f" && rm -f "$f"
			echo "Old construction plan taken away: $f"
		fi
	done
	rm -f "$TOOLS/manifest.tmp"
}

# ---- restore: puts back the files the update replaced, and takes away the ones it added ----
restore() {
	[ -d update-backup ] || return 0
	echo
	echo "Putting the old construction plans back ..."
	if [ -f update-backup/added.txt ]; then
		tr -d '\r' < update-backup/added.txt | tr '\\' '/' | while IFS= read -r f; do [ -n "$f" ] && rm -f "$f"; done
	fi
	[ -d update-backup/files ] && cp -Rf update-backup/files/. .
	chmod +x Linux/*.sh "Current Build/Linux/"*.sh 2>/dev/null
	echo "The station was not changed: the version you had is still in \"Current Build\"."
	echo "Run this again later, or download the program from https://github.com/heromedel/Federation-Home-Planet"
}

pause() { echo; printf "   Press Enter to close. "; read -r _; }

plans

case "$1" in
	update)
		DOING="Reconstructing"
		DONE="Reconstructed"
		clear 2>/dev/null
		echo "=========================================================="
		echo "   THE FEDERATION HOME PLANET STATION"
		echo "   Construction Yard: new construction plans"
		[ -n "$PLANS" ] && echo "   Construction plans on hand: $PLANS"
		echo "=========================================================="
		prune
		if construct; then launch; exit 0; fi
		restore
		pause
		exit 1 ;;
	build)
		construct && exit 0
		exit 1 ;;
esac

clear 2>/dev/null
echo "=========================================================="
echo "   THE FEDERATION HOME PLANET STATION"
echo "   Construction Yard"
[ -n "$PLANS" ] && echo "   Construction plans on hand: $PLANS"
echo "=========================================================="
echo
echo "   0: Exit"
echo "   1: Construct Federation Home Planet Station"
echo "   2: Construct Federation Home Planet Station with Quick Link"
echo "      (adds a Quick Link to the Station Interface in your app menu and on your desktop)"
echo "   3: Construct Federation Home Planet Station and establish communications"
echo "      (Launches Federation Home Planet)"
echo
printf "   Input -> "
read -r choice
case "$choice" in
	1) construct ;;
	2) construct && quicklink ;;
	3) if construct; then launch; exit 0; fi ;;
	*) exit 0 ;;
esac
if [ -z "$BUILT" ]; then pause; exit 1; fi
echo
echo "   0: Exit"
echo "   1: Launch the Station Interface"
echo
printf "   Input -> "
read -r choice
[ "$choice" = "1" ] && launch
exit 0
