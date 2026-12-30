#!/bin/bash
# Tests factory-project-status.sh with a simulated gh, without network access.
set -uo pipefail
SCRIPT="$(cd "$(dirname "$0")/.." && pwd)/factory-project-status.sh"
T="$(mktemp -d)"; trap 'rm -rf "$T"' EXIT
export FACTORY_CONFIG="$T/config" FACTORY_LOG="$T/log" CALLS="$T/calls"
mkdir "$T/bin"; export PATH="$T/bin:$PATH"
cat > "$T/bin/gh" <<'G'
#!/bin/bash
echo "$*" >> "$CALLS"
[[ "$2" == "${FAIL_ON:-}" ]] && { echo "HTTP 502" >&2; exit 1; }
case "$2" in
  view)       echo '{"id":"PRJ"}' ;;
  field-list) echo '{"fields":[{"id":"F0","name":"Title"},{"id":"F1","name":"Status","options":[{"id":"O1","name":"Queued"},{"id":"O2","name":"In Progress"},{"id":"O3","name":"Testing"}]}]}' ;;
  item-add)   echo '{"id":"ITEM"}' ;;
  item-edit)  ;;
  *) exit 1 ;;
esac
G
chmod +x "$T/bin/gh"
config() { printf 'PROJECT_OWNER=org\nPROJECT_NUMBER=7\nSTATUS_RELEASED=Queued\nSTATUS_WORKING="In Progress"\nSTATUS_ACCEPTANCE=Testing\n' > "$FACTORY_CONFIG"; }
failed=0
check() { if eval "$2"; then echo "ok   $1"; else echo "FAIL $1"; failed=1; fi; }
run() { : > "$CALLS"; : > "$FACTORY_LOG"; "$SCRIPT" "$@" > /dev/null 2> "$T/err"; rc=$?; }

run 12 working
check "no configuration: nothing happens" '[[ $rc -eq 0 && ! -s "$CALLS" ]]'
config
run '#12' working
check "working sets In Progress" '[[ $rc -eq 0 ]] && grep -q -- "item-edit --id ITEM --project-id PRJ --field-id F1 --single-select-option-id O2" "$CALLS"'
check "issue is added by its address" 'grep -q -- "item-add 7 --owner org --url https://github.com/jlawyerorg/j-lawyer-org/issues/12 " "$CALLS"'
run 12 released;   check "released sets Queued" 'grep -q "option-id O1" "$CALLS"'
run 12 acceptance; check "acceptance sets Testing" 'grep -q "option-id O3" "$CALLS"'
for step in view field-list item-add item-edit; do
  export FAIL_ON=$step; run 12 working
  check "failure of $step is logged and does not stop the job" '[[ $rc -eq 0 ]] && grep -q "ERROR issue 12" "$FACTORY_LOG"'
done
unset FAIL_ON
sed -i 's/"In Progress"/Unbekannt/' "$FACTORY_CONFIG"; run 12 working
check "unknown status: logged, issue not added" '[[ $rc -eq 0 ]] && grep -q "no status" "$FACTORY_LOG" && ! grep -q item-add "$CALLS"'
echo 'PROJECT_OWNER=org' > "$FACTORY_CONFIG"; run 12 working
check "incomplete configuration is logged" '[[ $rc -eq 0 && ! -s "$CALLS" ]] && grep -q "not configured" "$FACTORY_LOG"'
config
run 12 Done;       check "Done is rejected" '[[ $rc -eq 2 && ! -s "$CALLS" ]]'
run '12;id' working; check "invalid issue number is rejected" '[[ $rc -eq 2 && ! -s "$CALLS" ]]'
exit $failed
