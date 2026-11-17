#!/usr/bin/env bash
# Reviews every part-*.txt of <inputs> with Claude, at most <jobs> at a time, so that a large pull request
# fits in the time limit of the step: each part repeats the reference documents, and reviewing the parts one
# after the other exceeded 30 minutes (pipeline #104). For each part-NNNN.txt it writes part-NNNN.md (the
# review), part-NNNN.err (stderr) and part-NNNN.status (the exit code of claude) in <outputs>. It never judges
# a review: the pipeline reads the files in order and applies the same checks as before. Each finished part is
# reported on stdout with its exit code and the seconds since the start of the reviews.
#
# Usage: review-parts.sh <inputs> <outputs> <instructions-file> <prompt> [jobs]
set -euo pipefail

if [ "$#" -lt 4 ]; then
  echo "Usage: review-parts.sh <inputs> <outputs> <instructions-file> <prompt> [jobs]" >&2
  exit 2
fi

export REVIEW_OUTPUTS="$2"
export REVIEW_INSTRUCTIONS="$3"
export REVIEW_PROMPT="$4"
JOBS="${5:-3}"
REVIEW_START="$(date +%s)"
export REVIEW_START
mkdir "$REVIEW_OUTPUTS"

review_part() {
  local input="$1"
  local name
  name="$(basename "$input" .txt)"
  local status=0
  claude --append-system-prompt-file "$REVIEW_INSTRUCTIONS" --print "$REVIEW_PROMPT" --tools "" \
    < "$input" > "$REVIEW_OUTPUTS/$name.md" 2> "$REVIEW_OUTPUTS/$name.err" || status=$?
  echo "$status" > "$REVIEW_OUTPUTS/$name.status"
  # Progress in the log: after a timeout, it shows which parts were done.
  echo "Partie $name terminée (code $status, $(( $(date +%s) - REVIEW_START )) s)"
}
export -f review_part

# A failed review is recorded in its .status file, never by the exit code of xargs: every part is reviewed.
find "$1" -name 'part-*.txt' -print0 | sort -z | xargs -0 -n 1 -P "$JOBS" bash -c 'review_part "$1"' _
