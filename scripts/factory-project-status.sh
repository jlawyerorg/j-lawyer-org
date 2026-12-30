#!/bin/bash
#
# Sets the status of an issue in the configured GitHub project and adds the issue to
# the project if necessary. Used by /factory:job and the label start.
#
# Usage: factory-project-status.sh <issue-number> <released|working|acceptance>
#
# Configuration: $FACTORY_CONFIG or ~/.config/j-lawyer-factory/config, shell syntax, see
# openspec/changes/add-software-factory-workflow/orca-setup.md. Nothing happens without it.
#
# A failure is logged and never stops the caller: the exit code is 0 unless the script is
# called incorrectly (2).
set -uo pipefail

CONFIG="${FACTORY_CONFIG:-$HOME/.config/j-lawyer-factory/config}"
LOG="${FACTORY_LOG:-$HOME/.cache/j-lawyer-factory/project-status.log}"

log() {
  echo "factory-project-status: $*" >&2
  mkdir -p "$(dirname "$LOG")" 2>/dev/null && echo "$(date -Is) $*" >> "$LOG" 2>/dev/null
  return 0
}
fail() { log "ERROR issue ${ISSUE}: $*"; exit 0; }

if [[ $# -ne 2 || ! "$1" =~ ^#?[0-9]+$ || ! "$2" =~ ^(released|working|acceptance)$ ]]; then
  echo "Usage: $0 <issue-number> <released|working|acceptance>" >&2
  exit 2
fi
ISSUE="${1#\#}"

if [[ ! -f "$CONFIG" ]]; then
  echo "factory-project-status: no configuration ($CONFIG), nothing to do" >&2
  exit 0
fi
# shellcheck source=/dev/null
source "$CONFIG" || fail "configuration $CONFIG cannot be read"

case "$2" in
  released)   STATUS="${STATUS_RELEASED:-}" ;;
  working)    STATUS="${STATUS_WORKING:-}" ;;
  acceptance) STATUS="${STATUS_ACCEPTANCE:-}" ;;
esac
OWNER="${PROJECT_OWNER:-}"; NUMBER="${PROJECT_NUMBER:-}"
ISSUE_REPO="${ISSUE_REPO:-jlawyerorg/j-lawyer-org}"
[[ -n "$OWNER" && -n "$NUMBER" && -n "$STATUS" ]] \
  || fail "PROJECT_OWNER, PROJECT_NUMBER or the status name for '$2' is not configured"

# $1 = python expression on d (the JSON document from stdin); $2 = optional argument a
json() { python3 -c 'import json,sys
d=json.load(sys.stdin); a=sys.argv[2] if len(sys.argv)>2 else ""
print(eval(sys.argv[1]))' "$@" 2>/dev/null; }

project="$(gh project view "$NUMBER" --owner "$OWNER" --format json)" || fail "project $OWNER/$NUMBER is not available"
project_id="$(json 'd["id"]' <<< "$project")" || fail "project id is missing"

fields="$(gh project field-list "$NUMBER" --owner "$OWNER" --limit 100 --format json)" || fail "fields of the project are not available"
ids="$(json 'next(f["id"]+" "+o["id"] for f in d["fields"] if f["name"]=="Status" for o in f.get("options",[]) if o["name"]==a)' "$STATUS" <<< "$fields")" \
  || fail "the project has no status '$STATUS'"

# item-add returns the existing item if the issue is already in the project
item="$(gh project item-add "$NUMBER" --owner "$OWNER" --url "https://github.com/$ISSUE_REPO/issues/$ISSUE" --format json)" \
  || fail "cannot be added to project $OWNER/$NUMBER"
item_id="$(json 'd["id"]' <<< "$item")" || fail "item id is missing"

gh project item-edit --id "$item_id" --project-id "$project_id" \
  --field-id "${ids% *}" --single-select-option-id "${ids#* }" > /dev/null || fail "status '$STATUS' cannot be set"
log "issue $ISSUE: $STATUS"
