#!/bin/sh
# Measures the payload size of existing EJB remote calls against a running server, or compares two
# measurements. See j-lawyer-client/src/test/java/com/jdimension/jlawyer/tools/EjbPayloadProbe.java.
#
#   scripts/ejb-payload-probe.sh measure <host> <port> <user> <password> <caseId> <from dd.MM.yyyy> <to dd.MM.yyyy> <outFile>
#   scripts/ejb-payload-probe.sh compare <before> <after>
#
# Measure once against a server built from master and once against one built from the branch,
# both on the same database, with the same arguments. The client must have been built
# (mvn -pl j-lawyer-client -am test-compile) - the probe itself does not depend on server version,
# because it only calls methods that exist on both.
set -e
cd "$(dirname "$0")/.."
CPFILE=j-lawyer-client/target/probe-classpath.txt
if [ ! -f "$CPFILE" ]; then
    mvn -q -o -pl j-lawyer-client dependency:build-classpath -Dmdep.outputFile=target/probe-classpath.txt -Dmdep.includeScope=test
fi
CP="$(cat "$CPFILE"):j-lawyer-client/target/classes:j-lawyer-client/target/test-classes"
exec "${JAVA_HOME:+$JAVA_HOME/bin/}java" -cp "$CP" com.jdimension.jlawyer.tools.EjbPayloadProbe "$@"
