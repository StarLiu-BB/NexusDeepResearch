#!/usr/bin/env bash
set -euo pipefail

if ! command -v brew >/dev/null 2>&1; then
  echo "Homebrew is not installed."
  echo "Install it first:"
  echo '/bin/bash -c "$(curl -fsSL https://raw.githubusercontent.com/Homebrew/install/HEAD/install.sh)"'
  exit 1
fi

echo "Installing JDK 17, Maven, Python 3.11, Docker Desktop, MySQL client, and Redis..."
brew install openjdk@17 maven python@3.11 mysql-client redis
brew install --cask docker

echo
echo "Installed. Next:"
echo "1. Open Docker Desktop once and wait until it is running."
echo "2. Add JAVA_HOME for openjdk@17 into ~/.zshrc:"
echo '   export JAVA_HOME="$(brew --prefix openjdk@17)/libexec/openjdk.jdk/Contents/Home"'
echo '   export PATH="$JAVA_HOME/bin:$PATH"'
echo "3. Add the DashScope env vars into ~/.zshrc."
echo "4. Run scripts/doctor.sh"
