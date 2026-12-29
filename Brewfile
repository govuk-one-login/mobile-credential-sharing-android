# Using this file:
# `brew bundle` in the root directory of the repository.

# terminal programs
brew "awscli" unless system "aws", "--version"
brew "cocogitto" unless system "cog", "--version"
brew "gh" unless system "gh", "--version"
brew "git-lfs" unless system "git", "lfs", "version"
brew "gnupg" unless system "gpg", "--version"
brew "gpg2" unless system "gpg2", "--version"
brew "gnu-sed" unless system "gsed", "--version"
brew "grpcurl" unless system "grpcurl", "-version"
brew "jq" unless system "jq", "--version"
brew "qrencode" unless system "qrencode", "--version"
brew "rbenv" unless system "rbenv", "--version"
brew "rbenv-bundler" unless system "which", "rbenv-bundler"
brew "ruby-build" unless system "ruby-build", "--version"
brew "shellcheck" unless system "shellcheck", "--version"
brew "vale" unless system "vale", "--version"
brew "zbar" unless system "zbarimg", "--version"

# Maestro drives the screens in the end-to-end test
tap "mobile-dev-inc/tap"
brew "mobile-dev-inc/tap/maestro" unless system "maestro", "--version"

# casks (binary apps, such as from installers) - if needed/ required
