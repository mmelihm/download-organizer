# Contributing

Contributions, bug reports, and documentation improvements are welcome.

## Workflow

1. Fork the repository and create a branch from `main`.
2. Keep changes focused and preserve compatibility with the shared `config.toml` schema.
3. Follow Conventional Commits (`feat:`, `fix:`, `docs:`, `ci:`, `chore:`).
4. Verify builds for the affected crates or platforms before opening a pull request.

## Pull Requests

- Describe the change concisely and list which platforms were verified.
- Avoid committing generated binaries, APKs, or signing keys.
- Ensure version numbers stay synchronized across `crates/*/Cargo.toml`, `android/app/build.gradle.kts`, and extension manifests when preparing a release.

## Bug Reports

Include:

- Operating system and architecture (`x86_64`, `arm64`, `arm32`)
- Application version
- Steps to reproduce and relevant error output

Remove personal file paths or sensitive data before posting logs.
