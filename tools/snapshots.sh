#!/usr/bin/env bash
#
# Refreshes the reference screenshots in docs/screenshots.
#
# Run this whenever the UI changes. The images are committed, so the diff is the
# review: if a screen moved and you did not mean it to, it shows up there.
#
#   ./tools/snapshots.sh
#
# Needs one connected device or emulator and nothing else; it builds the debug
# APK itself.
#
# Four things make the output stable enough to diff, which was the whole problem:
# before any of this, two runs a minute apart produced seven different files.
#
#   - The screen is forced to a fixed size and density, so layout cannot drift
#     with whatever the device happens to be set to.
#   - The status bar is cropped off. It is the only part of the capture that
#     changes on its own, and it is not the app's UI anyway. Everything below it
#     is byte-identical run to run, which was measured rather than assumed.
#   - Settings are pinned, so the dashboard period and bodyweight left behind by
#     whoever last used the device do not appear as changes nobody made.
#   - The device clock is pinned, and the seed is generated relative to it. Every
#     screen here is dated, so without this the Day header, the "3 days ago"
#     labels and the dashboard's week buckets all move overnight, and a refresh
#     on a different day diffs as a UI change that nobody made.
#
# The system navigation bar at the bottom is deliberately kept. It is where an
# inset bug shows up, and hiding it would hide exactly what is worth catching.
#
# Which emulator is part of the pinning, and is not pinned by this script because
# it cannot be. The committed images came off an API 35 AVD on the plain
# "default" system image with three-button navigation. The Google APIs image of
# the same API level has a taller status bar and boots with gesture navigation,
# and both of those move every pixel below them -- so a capture there rewrites
# all seven files and says nothing about the UI. If every image changes at once,
# suspect the device before the code.
#
# Navigation is by tapping fixed coordinates, which is exactly as fragile as it
# sounds. That is why every screen is checked for a string that only appears on
# it before anything is captured: a tap that lands in the wrong place fails the
# script instead of quietly saving a picture of the wrong screen.
set -euo pipefail

cd "$(dirname "$0")/.."

# Git Bash rewrites anything that looks like a Unix path before handing it to a
# Windows binary, so adb gets "C:/Program Files/Git/sdcard/..." and every shell
# command here fails on a read-only file system. Unset everywhere else, and
# ignored by every shell that is not MSYS.
export MSYS_NO_PATHCONV=1

ADB="${ADB:-adb}"
APP_ID="life.uncomplicated.debug"
ACTIVITY="$APP_ID/com.gowthaman.workout.MainActivity"
OUT="docs/screenshots"
FOLDER="/sdcard/Documents/uncomplicated"

WIDTH=1080
HEIGHT=1920
DENSITY=480
STATUS_BAR=100     # px of system status bar cropped off the top

# A screen taller than any real phone, for one capture.
#
# The food form is four groups of chips and a quantity stepper, and it is longer than
# 1920 pixels. Scrolling cannot reach the rest: an injected swipe lands a few pixels
# differently every run, and a few pixels moves every pixel in the image, so a scrolled
# capture is never byte-identical twice. A taller virtual screen draws the whole form at
# once with nothing moving, which is as reproducible as every other capture here.
TALL=4000

# The device clock is pinned to this while capturing. Every screen in this app is
# dated, and the seed is relative to "today", so without pinning the Day header,
# the "3 days ago" labels and the dashboard's week buckets all move overnight and
# a refresh on a different day diffs as a UI change. A Monday, so the Monday-start
# week buckets land predictably.
FAKE_DATE="2026-06-01 09:30:00"

say() { printf '\n==> %s\n' "$*"; }
die() { printf '\nFAILED: %s\n' "$*" >&2; exit 1; }

# adb may be a Windows binary while this script runs under Git Bash, in which case
# it cannot resolve a /tmp/... path. Hand it one the host understands.
host_path() {
    if command -v cygpath >/dev/null 2>&1; then cygpath -w "$1"; else printf '%s' "$1"; fi
}

command -v "$ADB" >/dev/null || die "adb not on PATH. Set ADB=/path/to/adb."
command -v ffmpeg >/dev/null || die "ffmpeg not on PATH; it crops the status bar off."
[ -n "$("$ADB" devices | sed -n '2p')" ] || die "no device. Start an emulator first."

# Which renderer drew the pixels is part of the pinning, and it is the one part this
# script cannot pin: the emulator picks it at boot, taking the host GPU when it can and
# falling back to SwiftShader when it cannot. The two disagree by a hair of antialiasing
# on every glyph -- invisible to look at, measured at 7/255 on 1.4% of the pixels, and
# more than enough to rewrite all ten files for no reason anybody can see in them.
#
# SwiftShader is the one to pin to, because it is software: the same on this machine, on
# a machine with a different graphics card, and on a CI runner with none. The committed
# images were captured on it.
RENDERER="$("$ADB" shell dumpsys SurfaceFlinger | sed -n 's/^GLES: //p' | head -1)"
case "$RENDERER" in
    *SwiftShader*) ;;
    *)
        say "WARNING: this emulator is not rendering with SwiftShader"
        echo "    ${RENDERER:-unknown renderer}"
        echo "    Every file will differ from the committed ones by a hair of"
        echo "    antialiasing. Relaunch the emulator with:"
        echo "        emulator -avd <name> -gpu swiftshader_indirect"
        ;;
esac

# ---------------------------------------------------------------- the device
restore() {
    say "restoring the device"
    # Back to real time first: leaving a device weeks in the past breaks TLS and is a
    # genuinely confusing thing to walk into later.
    "$ADB" shell "settings put global auto_time 1" >/dev/null 2>&1 || true
    "$ADB" shell su root date "$(date +%m%d%H%M%Y.%S)" >/dev/null 2>&1 || true
    "$ADB" shell wm size reset >/dev/null 2>&1 || true
    "$ADB" shell wm density reset >/dev/null 2>&1 || true
}
trap restore EXIT

say "pinning the screen to ${WIDTH}x${HEIGHT} @ ${DENSITY}"
"$ADB" shell wm size "${WIDTH}x${HEIGHT}" >/dev/null
"$ADB" shell wm density "$DENSITY" >/dev/null
"$ADB" shell settings put system accelerometer_rotation 0 >/dev/null
"$ADB" shell settings put system user_rotation 0 >/dev/null
"$ADB" shell svc power stayon true >/dev/null

# ------------------------------------------------------------------- the clock
# Needs an emulator, or a rooted device. A real phone cannot have its clock set
# and its screenshots will carry whatever today happens to be.
say "pinning the clock to $FAKE_DATE"
"$ADB" root >/dev/null 2>&1 || true
sleep 2
"$ADB" shell "settings put global auto_time 0" >/dev/null 2>&1 || true
"$ADB" shell "date $(date -d "$FAKE_DATE" +%m%d%H%M%Y.%S)" >/dev/null 2>&1 || true
# adb shell line endings carry a CR; strip anything that is not a digit or a
# dash rather than naming the character, which does not survive every editor.
PINNED="$("$ADB" shell date +%Y-%m-%d | sed 's/[^0-9-]//g')"
[ "$PINNED" = "${FAKE_DATE%% *}" ] ||
    die "could not set the device clock (got '$PINNED', wanted '${FAKE_DATE%% *}'). Emulator or rooted device required."

# ------------------------------------------------------------------ the data
# Dates are relative to the pinned clock, so every screen has something on it and
# the same something every time. Small on purpose: enough to fill a screen.
day() { date -d "${FAKE_DATE%% *} -$1 days" +%Y-%m-%d; }
month_of() { echo "${1%-*}"; }

SEED="$(mktemp -d)"
trap 'rm -rf "$SEED"; restore' EXIT

add_row() {   # add_row <prefix> <header> <date> <row>
    local file="$SEED/$1-$(month_of "$3").csv"
    [ -f "$file" ] || echo "$2" > "$file"
    echo "$4" >> "$file"
}

STRENGTH_H="id,date,exercise,set_no,reps,weight,unit,bodyweight,notes,logged_at"
CARDIO_H="id,date,activity,duration_sec,distance,dist_unit,notes,logged_at"
FOOD_H="id,date,item,purpose,scale,tags,qty,notes,logged_at"
# duration_min, not minutes. The app reads columns by name, so a seed with the wrong
# one is not an error -- every sleep row is simply dropped, silently, and the sleep
# panel has been photographed empty ever since sleep was added.
SLEEP_H="id,date,duration_min,quality,notes,logged_at"
STRESS_H="id,date,label,direction,weight,notes,logged_at"

n=0
for back in 0 2 4 7 9 11 14 16 18 21 23 25 28; do
    d="$(day $back)"
    w=$((45 + (back / 7) * 5))
    for set_no in 1 2 3; do
        n=$((n + 1))
        add_row strength "$STRENGTH_H" "$d" \
            "s$(printf '%011d' $n),$d,Bench press,$set_no,9,$w,kg,false,,17950000${n}000"
    done
    add_row sleep "$SLEEP_H" "$d" "n$(printf '%011d' $n),$d,450,OK,,17950000${n}000"
done
for back in 1 5 12 19 26; do
    d="$(day $back)"
    n=$((n + 1))
    add_row cardio "$CARDIO_H" "$d" \
        "c$(printf '%011d' $n),$d,Run,1860,5.4,km,,17950000${n}000"
done
for back in 0 0 0 1 3 6; do
    d="$(day $back)"
    n=$((n + 1))
    add_row food "$FOOD_H" "$d" \
        "f$(printf '%011d' $n),$d,Coffee,DRINK,2,DAIRY,1,,17950000${n}000"
    n=$((n + 1))
    add_row food "$FOOD_H" "$d" \
        "g$(printf '%011d' $n),$d,Idli,BREAKFAST,1,PLANTS,2,,17950000${n}000"
done
add_row stress "$STRESS_H" "$(day 0)" \
    "x00000000001,$(day 0),Deadline,ENHANCER,NOTABLE,,17950000999000"

say "seeding $(ls "$SEED" | wc -l) files into $FOLDER"
"$ADB" shell rm -rf "$FOLDER" >/dev/null
"$ADB" shell mkdir -p "$FOLDER" >/dev/null
"$ADB" push "$(host_path "$SEED")/." "$FOLDER/" >/dev/null

# ------------------------------------------------------------------ the build
say "building and installing"
./gradlew --no-daemon assembleDebug -q
"$ADB" install -r app/build/outputs/apk/debug/app-debug.apk >/dev/null
"$ADB" shell am force-stop "$APP_ID" >/dev/null

# ------------------------------------------------------------- the settings
# Without this the screenshots carry whatever the device happens to be set to,
# and the dashboard period, bodyweight and reminder list all turn up in the
# diff as changes nobody made. Everything is pinned except the folder grant,
# which is kept because losing it drops the app on the folder picker and there
# is no scripting a system file dialog.
#
# `pm clear` would be the obvious way to do this and is the wrong one: it takes
# the folder grant with it.
PREFS="/data/data/$APP_ID/shared_prefs/workoutlog.settings.xml"
FOLDER_URI="$(
    "$ADB" shell "run-as $APP_ID cat $PREFS 2>/dev/null" |
        sed -n 's/.*name="folder_uri">\([^<]*\)<.*/\1/p' | head -1
)"
[ -n "$FOLDER_URI" ] || die "the app has no data folder yet. Open it once and pick one, then re-run."

say "pinning the settings"
PREFS_XML="$(mktemp)"
cat > "$PREFS_XML" <<XML
<?xml version='1.0' encoding='utf-8' standalone='yes' ?>
<map>
    <string name="folder_uri">$FOLDER_URI</string>
    <int name="overload_period_days" value="7" />
    <string name="weight_unit">kg</string>
    <string name="distance_unit">km</string>
    <float name="weight_increment" value="2.5" />
    <int name="rep_min" value="8" />
    <int name="rep_max" value="12" />
    <int name="bw_rep_ceiling" value="15" />
    <float name="user_bodyweight_kg" value="75.0" />
    <string name="dashboard_period">MONTH</string>
    <boolean name="guide_seen" value="true" />
    <boolean name="reminder_enabled" value="false" />
    <string name="reminders"></string>
    <boolean name="biometric_lock" value="false" />
</map>
XML
"$ADB" shell "run-as $APP_ID sh -c 'cat > $PREFS'" < "$PREFS_XML"
rm -f "$PREFS_XML"

"$ADB" shell am start -n "$ACTIVITY" >/dev/null
sleep 8

# ---------------------------------------------------------------- the capture
mkdir -p "$OUT"

on_screen() {   # fails unless <marker> is somewhere in the view hierarchy
    "$ADB" shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1
    "$ADB" shell cat /sdcard/ui.xml | grep -q "$1"
}

shot() {        # shot <name> <marker> [height]
    local name="$1" marker="$2" height="${3:-$HEIGHT}"
    on_screen "$marker" || die "expected \"$marker\" on screen for '$name'. A tap missed, or the UI moved."
    # The .png suffix matters: without it ffmpeg reads the name as an image
    # sequence pattern and fails looking for frame numbers.
    local raw; raw="$(mktemp).png"
    "$ADB" exec-out screencap -p > "$raw"
    # Crop here rather than hide it on the device. The status bar is the only
    # part of the capture that changes by itself, and it is not the app.
    ffmpeg -loglevel error -i "$(host_path "$raw")" \
        -vf "crop=${WIDTH}:$((height - STATUS_BAR)):0:${STATUS_BAR}" -y "$OUT/$name.png"
    rm -f "$raw"
    printf '    %-28s %s\n' "$name.png" "ok"
}

tap() { "$ADB" shell input tap "$1" "$2" >/dev/null; sleep "${3:-3}"; }

# The four tabs sit at fixed x along the bottom bar at this resolution.
TAB_Y=1620
DAY_X=125; LIBRARY_X=401; DASHBOARD_X=677; SETTINGS_X=951

say "capturing"
tap $DAY_X $TAB_Y
shot "01-day" "Today"

tap 72 180                    # the (?) in the day header
shot "02-guide" "How it works\|What this is"
"$ADB" shell input keyevent 4 >/dev/null; sleep 2

tap 887 1404                  # Log
shot "03-log" "Log "
# The log screen is full-screen: its bottom bar is the kind selector, not the
# tabs, so there is nothing to tap down there to get out of it.
"$ADB" shell input keyevent 4 >/dev/null; sleep 2

tap $LIBRARY_X $TAB_Y
shot "04-library" "Library"

tap 540 938                   # first row in the library
shot "05-exercise" "best set"
"$ADB" shell input keyevent 4 >/dev/null; sleep 2

tap $DASHBOARD_X $TAB_Y
shot "06-dashboard" "days logged"

tap $SETTINGS_X $TAB_Y
shot "07-settings" "Data folder"

# Settings is an index, so its controls are one tap in. Training is the page worth
# having: units, the overload window, and one weight step per piece of equipment.
tap 540 690                   # the Training row
shot "08-settings-training" "Kilograms"
"$ADB" shell input keyevent 4 >/dev/null; sleep 2

# Last, because it is the only capture that types anything in, and the screen is
# left with a half-filled form behind it.
#
# It is worth the trouble. The strength form only exists once an exercise is named,
# and it is where the equipment chips, the step hint and the action button are -- so
# 03-log, which shows the empty picker, shows none of the controls anybody uses.
tap $DAY_X $TAB_Y
tap 887 1404                  # Log
"$ADB" shell input tap 540 640 >/dev/null; sleep 1     # the exercise field
# A name with no history behind it, deliberately. An exercise the seed knows puts five
# previous sessions and a suggestion card above the form, which pushes the controls off
# the bottom -- and they cannot be scrolled to. An injected swipe lands a few pixels
# differently every run, even as a slow drag, and a few pixels moves every pixel in the
# image: two runs of a scrolled capture are never byte-identical, which is the one
# property this whole directory rests on. A form short enough to need no scrolling is.
"$ADB" shell input text "Overhead%spress" >/dev/null; sleep 2
# The keyboard's own done key, not back. Back closes the keyboard and leaves the field
# focused, and a focused field has a caret blinking in it -- which lands in whatever
# phase the capture happens to catch, and makes the image differ from run to run for a
# reason that has nothing to do with the UI. Done clears the focus with it. The wait is
# for the keyboard to finish sliding out, which also moves pixels while it happens.
"$ADB" shell input keyevent 66 >/dev/null; sleep 5
# "Barbell" appears on the strength form and nowhere else in the app. "Add set" would
# also match the Day screen, which is how a picture of the wrong screen got saved the
# first time this capture was written.
shot "09-log-strength" "Barbell"

# The food form, on the taller screen, because it is the one form that does not fit.
#
# Straight across from the strength form rather than back out to the Day screen and in
# again: the log screen survives the resize with its state, and the kind selector is at
# the top of it, which is the half of the layout that does not move when the screen
# grows. Nothing here depends on where the bottom of the screen ended up.
"$ADB" shell wm size "${WIDTH}x${TALL}" >/dev/null; sleep 5
# The third of five segments, which is where Food is with this seed -- the selector
# orders the kinds by what gets logged most, so its positions are a property of the
# seeded data rather than of the layout. The marker below is what catches it if that
# ever changes: a tap on the wrong segment lands on the wrong form, not on nothing.
"$ADB" shell input tap 540 430 >/dev/null; sleep 3         # the Food segment
"$ADB" shell input tap 540 640 >/dev/null; sleep 1         # the item field
"$ADB" shell input text "Burger" >/dev/null; sleep 2
"$ADB" shell input keyevent 66 >/dev/null; sleep 5
shot "10-log-food" "WHAT IT WAS FOR" "$TALL"
"$ADB" shell wm size "${WIDTH}x${HEIGHT}" >/dev/null; sleep 3

say "done — $(ls "$OUT"/*.png | wc -l) images in $OUT"
echo "    Review the diff. An unintended change shows up there and nowhere else."
