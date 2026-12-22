#!/bin/sh
set -e

# A JGit clone of a bind-mounted repository with many loose objects packs them all over the mount and
# can exceed its read timeout. git copies the objects once; the server then opens this clone and only
# fetches new commits from the same origin.
if [ -n "$CONFIG_GIT_BASEDIR" ] && [ -n "$CONFIG_GIT_URI" ]; then
	rm -rf "$CONFIG_GIT_BASEDIR"
	git -c safe.directory='*' clone --quiet --branch "${CONFIG_GIT_LABEL:-main}" "$CONFIG_GIT_URI" "$CONFIG_GIT_BASEDIR"
fi

exec java -jar /app/app.jar "$@"
