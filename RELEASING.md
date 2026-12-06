# Releasing an update

1. Change the number in `VERSION` (for example `1.2.0`).
2. Write what changed at the top of `CHANGELOG.md` (the release notes use this file).
3. Commit and push, then either publish a release on GitHub (Releases, Draft a new release, tag `v1.2.0`, paste the changelog, Publish), or tag and push:

   ```sh
   git commit -am "Reze 1.2.0"
   git tag v1.2.0
   git push && git push --tags
   ```

GitHub Actions builds `Reze-Client-Setup.exe` and publishes the release. Every installed Reze checks the latest release when it opens, shows "Reze 1.2.0 is ready" in the sidebar, and installs it with one click: it downloads the installer, checks its SHA-256, updates in place and reopens.
