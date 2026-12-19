#!/bin/bash
# Needs JDK 25, plus the game and library jars in ../lib (26.4.1) and ../lib263 (26.3)
set -e; cd "$(dirname "$0")"; unset JAVA_TOOL_OPTIONS _JAVA_OPTIONS
J=${JDK25:-/usr/lib/jvm/java-25-openjdk-amd64}/bin; V=1.2.1
build() { # folder, game version, loader, libs
  rm -rf out/$2; mkdir -p out/$2
  $J/javac --release 25 -proc:none -nowarn -cp "$(ls $4/*.jar | tr '\n' ':')" -d out/$2 $(find src $1 -name '*.java')
  cp -r res/* out/$2/
  sed -i "s/@MC@/~$2/;s/@LOADER@/>=$3/;s/@V@/$V/" out/$2/fabric.mod.json
  $J/jar --create --file echosky-$V+mc$2.jar -C out/$2 .
}
build v26.4 26.4.1 0.20.0 ../lib
build v26.3 26.3 0.19.0 ../lib263
