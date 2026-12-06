#!/usr/bin/env bash
# What can be built in a service right now. Read-only. See developer-guide.md.
#
#   scripts/service-status.sh [service] [--porcelain]
#
# service defaults to the package that owns the current directory.
# A cross-package blocker <pkg>#NN counts as done when its ticket file on STATUS_REF
# (default origin/main) has "**Status:** done". The service's own tickets are read from
# the working tree, so tickets closed earlier on this branch count as done.
#
# Porcelain output, one record per line:
#   DONE <NN> | READY <NN> <title> | BLOCKED <NN> <missing blockers,...>
#   CC <CC-NNN> <PENDING|IN-PROGRESS>  |  NEXT_CC <NNN>  |  CONTRACT <open|done|none>
set -euo pipefail

ROOT="$(git rev-parse --show-toplevel)"
# shellcheck source=lib/packages.sh
. "$ROOT/scripts/lib/packages.sh"

PKG=""; PORCELAIN=0
for a in "$@"; do
  case "$a" in
    --porcelain) PORCELAIN=1 ;;
    -h|--help) sed -n 2,14p "$0"; exit 0 ;;
    *) PKG="$a" ;;
  esac
done
if [ -z "$PKG" ]; then
  REL="$(git rev-parse --show-prefix)"; REL="${REL%/}"
  PKG="$(pkg_from_path "$REL")" || { echo "service-status: run inside a service directory or pass a service name" >&2; exit 2; }
fi
pkg_dir "$PKG" >/dev/null || { echo "service-status: unknown service '$PKG'" >&2; exit 2; }
cd "$ROOT"

REF="${STATUS_REF:-}"
if [ -z "$REF" ]; then
  if git rev-parse --verify -q origin/main >/dev/null; then REF="origin/main"; else REF="main"; fi
fi

# --- ticket rows for this service: NN|title|blockers -------------------------------------
ROWS="$(awk -v pkg="$PKG" '
  /^## / { insec = ($2 == pkg); next }
  insec && /^\| \[[0-9]+\]/ {
    n = split($0, c, "|")
    num = c[2]; gsub(/^ *\[|\].*$/, "", num)
    title = c[3]; gsub(/^ +| +$/, "", title)
    blk = c[4]; gsub(/ /, "", blk)
    print num "|" title "|" blk
  }' .scratch/INDEX.md)"
[ -n "$ROWS" ] || { echo "service-status: no tickets for '$PKG' in .scratch/INDEX.md" >&2; exit 2; }

ticket_file_wt() { ls "$(pkg_dir "$1")/issues/$2-"*.md 2>/dev/null | head -1 || true; }
is_done_wt() {
  local f; f="$(ticket_file_wt "$1" "$2")"
  [ -n "$f" ] && grep -qE '^\*\*Status:\*\* *done' "$f"
}
is_done_ref() {
  local f
  f="$(git ls-tree --name-only "$REF" "$(pkg_dir "$1")/issues/" 2>/dev/null | grep -E "/$2-[^/]*\.md$" | head -1 || true)"
  [ -n "$f" ] && git show "$REF:$f" | grep -qE '^\*\*Status:\*\* *done'
}

# --- classify --------------------------------------------------------------------------
DONE=" "; READY=" "; READY_LIST=""; BLOCKED_OUT=""
CROSS_OK_CACHE=" "; CROSS_BAD_CACHE=" "
cross_done() {   # memoised is_done_ref for "pkg#NN"
  case "$CROSS_OK_CACHE" in *" $1 "*) return 0 ;; esac
  case "$CROSS_BAD_CACHE" in *" $1 "*) return 1 ;; esac
  if is_done_ref "${1%%#*}" "${1##*#}"; then CROSS_OK_CACHE="$CROSS_OK_CACHE$1 "; return 0
  else CROSS_BAD_CACHE="$CROSS_BAD_CACHE$1 "; return 1; fi
}

while IFS='|' read -r num _ _; do
  is_done_wt "$PKG" "$num" && DONE="$DONE$num "
done <<< "$ROWS"

# Fixpoint: a ticket is READY when every cross blocker is done on REF and every own blocker
# is done or READY. Rows are processed repeatedly so order in INDEX.md does not matter.
changed=1
while [ "$changed" = 1 ]; do
  changed=0
  while IFS='|' read -r num title blk; do
    case "$DONE$READY" in *" $num "*) continue ;; esac
    ok=1
    IFS=',' read -ra bs <<< "${blk//—/}"
    for b in ${bs[@]+"${bs[@]}"}; do
      [ -z "$b" ] && continue
      case "$b" in
        \#*) case "$DONE$READY" in *" ${b#\#} "*) ;; *) ok=0 ;; esac ;;
        *#*) cross_done "$b" || ok=0 ;;
      esac
    done
    if [ "$ok" = 1 ]; then READY="$READY$num "; READY_LIST="$READY_LIST$num|$title"$'\n'; changed=1; fi
  done <<< "$ROWS"
done

while IFS='|' read -r num title blk; do
  case "$DONE$READY" in *" $num "*) continue ;; esac
  missing=""
  IFS=',' read -ra bs <<< "${blk//—/}"
  for b in ${bs[@]+"${bs[@]}"}; do
    case "$b" in
      ""|\#*) ;;
      *#*) cross_done "$b" || missing="$missing${missing:+,}$b" ;;
    esac
  done
  [ -z "$missing" ] && missing="(waits on own blocked tickets: $blk)"
  BLOCKED_OUT="$BLOCKED_OUT$num|$title|$missing"$'\n'
done <<< "$ROWS"

# --- contract ticket and ledger ----------------------------------------------------------
CONTRACT="none"
f01="$(ticket_file_wt "$PKG" 01)"
if [ -n "$f01" ] && grep -qiE '^# 01: Publish' "$f01"; then
  case "$DONE" in *" 01 "*) CONTRACT="done" ;; *) CONTRACT="open" ;; esac
fi

CCS="$(awk -v pkg="$PKG" '
  /^### CC-[0-9]+/ { cc = $2 }
  cc != "CC-000" && $0 ~ "^- \\[ \\] " pkg ": (PENDING|IN-PROGRESS)" {
    st = $0; sub("^- \\[ \\] " pkg ": ", "", st); sub(/ .*/, "", st); print cc " " st
  }' CONTRACT-CHANGES.md)"
LAST_CC="$( { git show "$REF:CONTRACT-CHANGES.md" 2>/dev/null; cat CONTRACT-CHANGES.md; } \
  | grep -oE 'CC-[0-9]{3}' | sed 's/CC-//' | sort -n | tail -1 || true)"
NEXT_CC="$(printf '%03d' $((10#${LAST_CC:-0} + 1)))"

# --- output ------------------------------------------------------------------------------
if [ "$PORCELAIN" = 1 ]; then
  echo "CONTRACT $CONTRACT"
  for n in $DONE; do echo "DONE $n"; done
  printf '%s' "$READY_LIST" | while IFS='|' read -r n t; do echo "READY $n $t"; done
  printf '%s' "$BLOCKED_OUT" | while IFS='|' read -r n _ m; do echo "BLOCKED $n $m"; done
  [ -z "$CCS" ] || echo "$CCS" | sed 's/^/CC /'
  echo "NEXT_CC $NEXT_CC"
  exit 0
fi

echo "== $PKG ($(pkg_dir "$PKG")), cross-package blockers checked on $REF =="
case "$CONTRACT" in
  open) echo "Contract ticket #01: OPEN -> /implement-spec runs in contract mode (branch contracts/$PKG/CC-$NEXT_CC-publish-$PKG)" ;;
  done) echo "Contract ticket #01: done" ;;
esac
echo
echo "Pending contract changes to adopt first:"
if [ -z "$CCS" ]; then echo "  none"; else echo "$CCS" | sed 's/^/  /'; fi
echo
echo "READY (build order):"
if [ -z "$READY_LIST" ]; then echo "  none - pick another service or wait for blockers to merge"
else printf '%s' "$READY_LIST" | while IFS='|' read -r n t; do echo "  #$n  $t"; done; fi
echo
echo "BLOCKED (later run):"
if [ -z "$BLOCKED_OUT" ]; then echo "  none"
else printf '%s' "$BLOCKED_OUT" | while IFS='|' read -r n t m; do echo "  #$n  $t"; echo "        needs: $m"; done; fi
echo
echo "Done: $(echo $DONE | wc -w | tr -d ' ') of $(printf '%s\n' "$ROWS" | wc -l | tr -d ' ')"
