#!/bin/sh

##############################################################################
#
#   Gradle start up script for UN*X
#
##############################################################################

# Attempt to set APP_HOME
# Resolve links: $0 may be a link
PRG="$0"
# Need this for relative symlinks.
while [ -h "$PRG" ] ; do
    ls=$(ls -ld "$PRG")
    link=$(expr "$ls" : '.*-> \(.*\)$')
    if expr "$link" : '/.*' > /dev/null; then
        PRG="$link"
    else
        PRG=$(dirname "$PRG")"/$link"
    fi
done
SAVED="$(pwd)"
cd "$(dirname \"$PRG\")/.." >/dev/null
APP_HOME="$(pwd -P)"
cd "$SAVED" >/dev/null

APP_NAME="Gradle"
APP_BASE_NAME=`basename "$0"`

# Add default JVM options here. You can also use JAVA_OPTS and GRADLE_OPTS to pass JVM options to this script.
DEFAULT_JVM_OPTS='"-Xmx64m" "-Xms64m"'

# Use the maximum available, or set MAX_HEAP to a value (e.g. "1g") to use a larger heap.
MAX_HEAP="1g"

warn () {
    echo "$*"
} >&2

die () {
    echo
    echo "$*"
    echo
    exit 1
} >&2

# OS specific support (must be 'true' or 'false').
cygwin=false
msys=false
darwin=false
nonstop=false
case "`uname`" in
  CYGWIN* )
    cygwin=true
    ;;
  Darwin* )
    darwin=true
    ;;
  MINGW* )
    msys=true
    ;;
  NONSTOP* )
    nonstop=true
    ;;
esac

CLASSPATH=$APP_HOME/gradle/wrapper/gradle-wrapper.jar

# Determine the Java command to use to start the JVM.
if [ -n "$JAVA_HOME" ] ; then
    if [ -x "$JAVA_HOME/jre/sh/java" ] ; then
        # IBM's JDK on AIX uses strange locations for the executables
        JAVACMD="$JAVA_HOME/jre/sh/java"
    else
        JAVACMD="$JAVA_HOME/bin/java"
    fi
    if [ ! -x "$JAVACMD" ] ; then
        die "ERROR: JAVA_HOME is set to an invalid directory: $JAVA_HOME

Please set the JAVA_HOME variable in your environment to match the
location of your Java installation."
    fi
else
    JAVACMD="java"
    which java >/dev/null 2>&1 || die "ERROR: JAVA_HOME is not set and no 'java' command could be found in your PATH.

Please set the JAVA_HOME variable in your environment to match the
location of your Java installation."
fi

# Increase the maximum file descriptors if we can.
if [ "$cygwin" = "false" -a "$darwin" = "false" -a "$nonstop" = "false" ] ; then
    MAX_FD_LIMIT=`ulimit -H -n`
    if [ $? -eq 0 ] ; then
        if [ "$MAX_FD" = "maximum" -o "$MAX_FD" = "max" ] ; then
            MAX_FD="$MAX_FD_LIMIT"
        fi
        ulimit -n $MAX_FD
        if [ $? -ne 0 ] ; then
            warn "Could not set maximum file descriptor limit: $MAX_FD"
        fi
    else
        warn "Could not query maximum file descriptor limit: $MAX_FD_LIMIT"
    fi
fi

# For Darwin, add options to specify how the application appears in the dock
if $darwin; then
    GRADLE_OPTS="$GRADLE_OPTS \"-Xdock:name=$APP_NAME\" \"-Xdock:icon=$APP_HOME/media/gradle.icns\""
fi

# For Cygwin or MSYS, switch paths to Windows format before running java
if [ "$cygwin" = "true" -o "$msys" = "true" ] ; then
    APP_HOME=`cygpath --path --mixed "$APP_HOME"`
    CLASSPATH=`cygpath --path --mixed "$CLASSPATH"`
    JAVACMD=`cygpath --path --mixed "$JAVACMD"`

    # We build the pattern for arguments to be converted via cygpath
    ROOTDIRSRAW=`find -L / -maxdepth 1 -mindepth 1 -type d 2>/dev/null`
    SEP=""
    for dir in $ROOTDIRSRAW ; do
        ROOTDIRS="$ROOTDIRS$SEP$dir"
        SEP="|"
    done
    OURCYGPAT="(^($ROOTDIRS))"
    # Add a user-defined pattern to the cygpath arguments
    if [ -n "$GRADLE_CYGPAT" ] ; then
        OURCYGPAT="$OURCYGPAT|($GRADLE_CYGPAT)"
    fi
    # Convert the arguments to cygpath format
    MINGW_ARG_COUNT=$#
    for arg in "$@" ; do
        CHECK=`echo "$arg"|egrep -c "$OURCYGPAT" -`
        ### Determine if arguments is not converted (e.g. a directory to convert)
        if [ $CHECK -eq 0 ] ; then
            ARG_COUNT=`expr $ARG_COUNT + 1`
            ARGV[$ARG_COUNT]="$arg"
        else
            ARG_COUNT=`expr $ARG_COUNT + 1`
            ARGV[$ARG_COUNT]=`cygpath --path --mixed "$arg"`
        fi
    done
    set -- "${ARGV[@]}"
fi

# Collect all arguments for the java command, following the shell quoting order:
#   * EVALUATION ORDER:
#       1. JVM_OPTS
#       2. DEFAULT_JVM_OPTS
#       3. GRADLE_OPTS
#       4. GRADLE_APP_OPTS (currently not used)
#   * Appended at the end:
#       - "$@"
#
# Escape double quotes and backslashes in values and add quotes around the whole string.
eval set -- $(
        for var in DEFAULT_JVM_OPTS JAVA_OPTS GRADLE_OPTS ; do
            eval "val=\$$var"
            [ -n "$val" ] && printf '%s\n' "$val"
        done
    )

# Execute Gradle
exec "$JAVACMD" "-Xmx$MAX_HEAP" -classpath "$CLASSPATH" org.gradle.wrapper.GradleWrapperMain "$@"
