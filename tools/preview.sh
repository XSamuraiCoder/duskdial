#!/data/data/com.termux/files/usr/bin/bash
# usage: tools/preview.sh OUTDIR
set -euo pipefail
out=$(realpath "$1")
cd "$(dirname "$0")/.."
JAR=$PREFIX/share/java/android.jar
tmp=$(mktemp -d)
javac --release 8 -nowarn -cp "$JAR" -d "$tmp" src/com/duskdial/app/{Face,ClockView,Ui,SettingsScreen,Pomodoro,Widget,Scenes,Sheet,Toggle,LightWatcher,Prefs,EditBar,BlockArt,Fonts,Agenda,Music,MusicAccess,Weather,AppWidgets,Nits}.java tools/*.java
d8 --min-api 28 --lib "$JAR" --output "$tmp" $(find "$tmp" -name '*.class')
chmod 400 "$tmp/classes.dex"
CLASSPATH="$tmp/classes.dex" LD_PRELOAD= LD_LIBRARY_PATH= /system/bin/app_process -Xnoimage-dex2oat / com.duskdial.app.Preview "$out"
rm -rf "$tmp"
