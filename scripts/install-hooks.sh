#!/bin/sh
set -eu

cd "$(git rev-parse --show-toplevel)"
git config --local core.hooksPath .githooks
echo "Installed repository hooks: pre-commit runs staged lints and requires human approval for base changes."
