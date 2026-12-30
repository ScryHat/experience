#!/usr/bin/env bash
# Starts a NeoForge server, checks with commands that the settings work there, and stops it. The game tests cover the
# details, but only run on Fabric. Arguments are passed to Gradle, e.g. -Pminecraft=26.2.
set -uo pipefail
cd "$(dirname "$0")/.."
log=$(mktemp)

{
	for _ in {1..1200}; do
		if grep -qE 'Done \(|BUILD (FAILED|SUCCESSFUL)' "$log"; then break; fi
		sleep 1
	done
	sed 's/^\t*//' <<-'COMMANDS'
		experience scaling reset
		experience scaling check
		experience scaling check 1
		experience scaling mob zombie
		experience scaling mob arrow
		experience scaling gain 40
		xp scaling mode soft_cap
		experience scaling set soft_cap.growth_percent 20
		reload
		experience scaling
		experience scaling check
		experience scaling reset
		summon minecraft:experience_orb 0 100 0 {Value:5}
		stop
	COMMANDS
} | ./gradlew --no-daemon --max-workers=2 "$@" :neoforge:runServer 2>&1 | tee "$log"

for check in 'From level 50: 822 \(822\)' 'From level 50: 283 \(283\)' \
	'Zombie: 5 points$' 'Zombie \(baby\): 12 points$' "minecraft:arrow isn't a mob" 'Players gain 40% experience$' \
	'Levels: soft_cap .*, start_level 30, growth_percent 20$' 'From level 50: 9,045 \(822\)' \
	"Experience is the base game's again" 'Summoned new Experience Orb'; do
	if ! grep -qE "$check" "$log"; then
		echo "Missing: $check"
		exit 1
	fi
done
if grep -E 'Mixin apply .*failed|scryhatexperience.*InjectionError' "$log"; then
	exit 1
fi
echo "The settings work on NeoForge."
