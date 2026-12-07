# BakeFlow – Development Environment Setup

> **Step:** 1.2, updated at the end of Phase 2 (07-Dec-2026) to match the verified setup · **Primary platform:** macOS on Apple Silicon (M1–M4), zsh · Notes for Windows and Linux at the end

## Table of Contents

1. [What You Will Install](#1-what-you-will-install)
2. [Step-by-Step macOS Setup](#2-step-by-step-macos-setup)
3. [IDE Setup](#3-ide-setup)
4. [Supporting Tools](#4-supporting-tools)
5. [Verify Every Installation](#5-verify-every-installation)
6. [Ports Used Locally](#6-ports-used-locally)
7. [Common Problems and Fixes](#7-common-problems-and-fixes)
8. [Windows and Linux Notes](#8-windows-and-linux-notes)
9. [Project Files That Make the Setup Reproducible](#9-project-files-that-make-the-setup-reproducible)
10. [Related Documents](#10-related-documents)

---

## 1. What You Will Install

| Tool | Recommended way | Why this way |
|------|-----------------|--------------|
| Xcode Command Line Tools | `xcode-select --install` | Compilers and `git`, needed by Homebrew |
| Homebrew | Official installer | Standard macOS package manager |
| Git (latest) | Homebrew | Newer than the Apple-bundled version |
| **JDK 21 (Eclipse Temurin)** | **Homebrew cask `temurin@21`** | One JDK is all the project needs; the cask installs into `/Library/Java/JavaVirtualMachines` where macOS, IDEs and Maven find it. SDKMAN! is an alternative when several JDKs must be switched per project |
| **Maven** | **Maven Wrapper (`./mvnw`)** in the repository – no global install | Everyone, including CI, uses the identical Maven version ([ADR-018](../02-system-design/design-decisions.md#adr-018--maven-with-the-maven-wrapper)) |
| **Node.js 26 LTS** | **nvm** (Node Version Manager) | Reads the repository's `.nvmrc`; widely used. fnm is a faster alternative that reads the same file |
| **Docker** | **Colima** (used on the owner's company-managed Mac) or Docker Desktop | Runs MySQL, Redis and Testcontainers (OQ-26) |
| VS Code (or IntelliJ IDEA) | Homebrew cask | Editor with Java, Spring and React support |
| DBeaver Community | Homebrew cask | Database client |
| Bruno | Homebrew cask | API client whose collections are plain files kept in Git |

**Installs that need your password:** Homebrew **casks** that install system-wide packages (`temurin@21`, `docker-desktop`) run a macOS installer and ask for your administrator password (`sudo`). Formulae such as `colima` and `docker` do not.

---

## 2. Step-by-Step macOS Setup

Open **Terminal** (or iTerm2). Run each block, then the check shown after it.

### 2.1 Xcode Command Line Tools

```bash
xcode-select --install
```

Check: `xcode-select -p` prints a path such as `/Library/Developer/CommandLineTools`.

### 2.2 Homebrew

```bash
/bin/bash -c "$(curl -fsSL https://raw.githubusercontent.com/Homebrew/install/HEAD/install.sh)"
# Apple Silicon installs into /opt/homebrew; add it to your shell:
echo 'eval "$(/opt/homebrew/bin/brew shellenv)"' >> ~/.zprofile
eval "$(/opt/homebrew/bin/brew shellenv)"
brew --version
```

### 2.3 Git

```bash
brew install git gh
git config --global user.name  "Your Name"
git config --global user.email "you@example.com"
git config --global init.defaultBranch main
git config --global pull.rebase true
git config --global core.autocrlf input
# SSH key for GitHub
ssh-keygen -t ed25519 -C "you@example.com"
gh auth login          # choose SSH and upload the key
```

### 2.4 JDK 21 (Temurin via Homebrew)

```bash
brew install --cask temurin@21        # asks for your password
/usr/libexec/java_home -V             # lists installed JDKs
java -version                         # openjdk version "21.0.x" … Temurin
```

If an older JDK is also installed and `java -version` shows it, set `JAVA_HOME` in `~/.zshrc`:

```bash
export JAVA_HOME="$(/usr/libexec/java_home -v 21)"
```

Do **not** install a separate Oracle JDK.

### 2.5 Maven (via the wrapper)

Nothing to install. The repository contains `backend/mvnw`, `backend/mvnw.cmd` and `backend/.mvn/wrapper/maven-wrapper.properties` (Maven Wrapper 3.3.4, Maven 3.10.2), which download the pinned Maven on first use into `~/.m2/wrapper`. Always run `./mvnw …` from the `backend` folder, never `mvn …`.

### 2.6 Node.js 26 LTS via nvm

```bash
curl -o- https://raw.githubusercontent.com/nvm-sh/nvm/v0.39.7/install.sh | bash   # or a newer nvm release
source ~/.zshrc
cd <repository root>
nvm install            # installs the version in .nvmrc (26)
nvm use                # run in the repository whenever you open a new terminal
node -v                # v26.x.x
```

`.nvmrc` sits in the **repository root**, and nvm searches parent folders, so `nvm use` works in the root and in `frontend/`. The frontend's `.npmrc` sets `engine-strict=true`, so `npm ci` refuses to run on any Node version other than 26.

*Alternative – fnm:* `brew install fnm`, then add `eval "$(fnm env --use-on-cd --version-file-strategy=recursive --shell zsh)"` to `~/.zshrc`; it switches automatically when you enter the folder.

### 2.7 Docker (Colima)

Colima is free, open source and has no GUI. It is the option used on the owner's Mac.

```bash
brew install colima docker docker-compose
mkdir -p ~/.docker/cli-plugins
ln -sfn "$(brew --prefix)/opt/docker-compose/bin/docker-compose" ~/.docker/cli-plugins/docker-compose
colima start --cpu 4 --memory 8 --vm-type vz --vz-rosetta
docker compose version
```

Run `colima start` after each reboot (or `brew services start colima`).

**Testcontainers settings for Colima** (machine-specific – never put these in the repository; CI uses GitHub's default Docker and needs nothing):

1. `~/.testcontainers.properties` tells Testcontainers where Colima's Docker socket is:

   ```properties
   docker.host=unix:///Users/<you>/.colima/default/docker.sock
   ```

2. `~/.zshrc` tells Testcontainers which socket path to mount **inside** the VM (for its Ryuk clean-up container):

   ```bash
   export TESTCONTAINERS_DOCKER_SOCKET_OVERRIDE=/var/run/docker.sock
   ```

Restart VS Code (or the terminal) after changing `~/.zshrc`, so the Java test runner sees the variable.

**Option B – Docker Desktop:** `brew install --cask docker-desktop` (asks for your password), then *Settings → Advanced → Allow the default Docker socket to be used*, and give it at least 4 CPUs and 6–8 GB memory. No Testcontainers settings are needed. Licence: free for personal use, education and small businesses; larger companies need a paid subscription.

**Option C – OrbStack:** works with Testcontainers out of the box (`brew install --cask orbstack`). Free for personal use only.

---

## 3. IDE Setup

### 3.1 VS Code (recommended – one editor for Java and React)

```bash
brew install --cask visual-studio-code
# enable the "code" command: VS Code → Cmd+Shift+P → "Shell Command: Install 'code' command in PATH"
```

When you open the repository, VS Code offers the extensions recommended in `.vscode/extensions.json`:

| Extension | Purpose |
|-----------|---------|
| `vscjava.vscode-java-pack` | Java language server, debugger, Maven, test runner |
| `vmware.vscode-boot-dev-pack` | Spring Boot tools |
| `dbaeumer.vscode-eslint` | ESLint |
| `esbenp.prettier-vscode` | Prettier |
| `bradlc.vscode-tailwindcss` | Tailwind CSS IntelliSense |
| `bierner.markdown-mermaid` | Mermaid diagrams in Markdown preview |
| `editorconfig.editorconfig` | EditorConfig (indentation, line endings) |

Optional: `redhat.vscode-yaml` (YAML, GitHub Actions) and `ms-azuretools.vscode-containers` (Docker files and containers).

Shared settings live in `.vscode/settings.json`. Personal preferences, for example format on save, go in your **user** settings:

```json
{
  "editor.formatOnSave": true,
  "[typescript]": { "editor.defaultFormatter": "esbenp.prettier-vscode" },
  "[typescriptreact]": { "editor.defaultFormatter": "esbenp.prettier-vscode" },
  "files.eol": "\n"
}
```

Java formatting is **not** done by VS Code; run `./mvnw spotless:apply` before committing (CI fails on unformatted Java).

**`"java.autobuild.enabled": false` (in the shared `.vscode/settings.json`, decided in 3.1 slice 5).** The Java extension compiles with the Eclipse compiler into the same `backend/target/classes` folder that Maven uses. While a Maven build was running, it overwrote the MapStruct-generated mapper with a broken class (no `implements` clause), and the integration tests failed. With automatic building off, the editor still shows errors for open files, but only Maven writes to `target/`. Run *Java: Build Workspace* manually if you ever need the editor's own build. Restart VS Code after changing this setting.

### 3.2 IntelliJ IDEA (alternative)

```bash
brew install --cask intellij-idea
```

- Very strong Java and Maven support, refactoring and debugging.
- Enable **annotation processing** (Settings → Build → Compiler → Annotation Processors) for MapStruct.
- Install the *palantir-java-format* plugin to match Spotless, or run `./mvnw spotless:apply`.

---

## 4. Supporting Tools

| Tool | Install | Purpose |
|------|---------|---------|
| **DBeaver Community** (recommended) | `brew install --cask dbeaver-community` | Browse tables and run SQL. Connect to `localhost:3307`, database `bakeflow`, user and password from `.env` |
| **Bruno** (recommended) | `brew install --cask bruno` | API client. Collections are plain text files in the repository (`api-collections/`, added with the first business endpoints). For login, refresh and logout add the header `Origin: http://localhost:5173` (ADR-038) |
| Swagger UI | Built into the backend: <http://localhost:8080/swagger-ui.html> | Try endpoints from the browser |
| Mermaid preview | VS Code extension above; GitHub renders Mermaid natively | View and edit diagrams |
| `jq` | `brew install jq` | Pretty-print JSON in the terminal |
| Mailpit web inbox | Docker container, added in module 3.9 | See emails the app sends in development |

---

### 4.1 Calling the API from the terminal

Login, refresh and logout require an allowed `Origin` header; browsers send it, terminal clients must add it. Through the Vite proxy (or directly on 8080):

```bash
# log in (dev bootstrap admin) and keep the refresh cookie in a file
curl -s --noproxy '*' -c /tmp/bf.txt -X POST http://localhost:5173/api/v1/auth/staff/login \
  -H 'Origin: http://localhost:5173' -H 'Content-Type: application/json' \
  -d '{"username":"admin","password":"warm bread at dawn"}'
# use the accessToken from the response
curl -s --noproxy '*' http://localhost:5173/api/v1/auth/staff/me -H "Authorization: Bearer <accessToken>"
# refresh (rotates the cookie) and log out
curl -s --noproxy '*' -b /tmp/bf.txt -c /tmp/bf.txt -X POST http://localhost:5173/api/v1/auth/staff/refresh -H 'Origin: http://localhost:5173'
curl -s --noproxy '*' -b /tmp/bf.txt -X POST http://localhost:5173/api/v1/auth/staff/logout -H 'Origin: http://localhost:5173'
```

In the `dev` profile the cookie is not `Secure` (plain `http://localhost`); everywhere else it is.

## 5. Verify Every Installation

Values are those of the verified setup on 07-Dec-2026.

| Check | Command | Expected |
|-------|---------|----------|
| Homebrew | `brew --version` | `Homebrew 7.x` |
| Git | `git --version` | a recent 2.x version |
| Java | `java -version` | `openjdk version "21.0.13.1" … Temurin` (or a newer 21.0.x) |
| Maven (wrapper) | `cd backend && ./mvnw -v` | `Apache Maven 3.10.2 … Java version: 21.0.x` |
| nvm | `nvm --version` | prints a version (0.39.7 or newer) |
| Node | `nvm use && node -v` | `v26.x.x` (verified: v26.13.1) |
| npm | `npm -v` | `11.x` (bundled with Node 26) |
| Colima | `colima status` | "colima is running" |
| Docker | `docker version` | both Client and Server sections; Server `OS/Arch: linux/arm64` |
| Docker Compose | `docker compose version` | prints a version |
| Docker works | `docker run --rm hello-world` | "Hello from Docker!" |
| Local services | `docker compose ps` (in the repository) | `bakeflow-mysql` and `bakeflow-redis` both **healthy** |
| Testcontainers | `cd backend && ./mvnw -B verify` | `BUILD SUCCESS`, integration tests (`*IT`) run |

---

## 6. Ports Used Locally

| Port | Service | Notes |
|------|---------|-------|
| **8080** | Spring Boot backend (API, Swagger UI, Actuator) | `SERVER_PORT` can override |
| **5173** | Vite dev server (React app) | Proxies `/api` to `127.0.0.1:8080`; `strictPort`, so it fails instead of picking another port |
| **4173** | Vite preview (`npm run preview`) | Same proxy |
| **3307** | MySQL (Docker) | Container port 3306. **Host port 3307** avoids a Homebrew MySQL on 3306 (`MYSQL_HOST_PORT` in `.env`) |
| **6380** | Redis (Docker) | Container port 6379. **Host port 6380** avoids a Homebrew Redis on 6379 (`REDIS_HOST_PORT`). Not used by the backend until Phase 4 |
| 1025 / 8025 | Mailpit SMTP / web inbox | Added in module 3.9 |

Testcontainers uses **random free ports**, so tests never clash with these.

### Resolving a port conflict

```bash
lsof -nP -iTCP:3307 -sTCP:LISTEN       # who is using the port?
```

Then either stop the other program (`brew services stop mysql`, `docker stop <name>`), or change the host port in `.env` and, for MySQL, also `DB_URL` (the `dev` profile defaults to `jdbc:mysql://localhost:3307/bakeflow`).

---

## 7. Common Problems and Fixes

| Problem | Likely cause | Fix |
|---------|--------------|-----|
| `docker compose pull` / `docker run` fails with `lookup registry-1.docker.io on [::1]:53: … connection refused` | **Colima's DNS stopped working**, often after sleep or a network change | **`colima restart`**, then retry |
| Testcontainers: "Could not find a valid Docker environment" | Docker not running, or Testcontainers cannot find Colima's socket | `colima status`; check `~/.testcontainers.properties` and `TESTCONTAINERS_DOCKER_SOCKET_OVERRIDE` (section 2.7); `docker info` |
| Testcontainers works in the terminal but not in the IDE | The IDE was started before the environment variable existed | Quit and reopen the IDE (or start it from a terminal with `code .`) |
| `npm ci` fails with `EBADENGINE` | Wrong Node version (`engine-strict=true`) | `nvm use` in the repository |
| npm warns that install scripts were blocked (`fsevents`) | npm 11 blocks dependency install scripts by default | Harmless: file watching and hot reload still work. Leave it blocked |
| `curl http://localhost:…` returns a proxy error page, but the browser works | A corporate `http_proxy` is set and `localhost` is not in `no_proxy` | Use `curl --noproxy '*' …`, or add `localhost` to `no_proxy`. The Vite proxy targets `127.0.0.1` for the same reason |
| Vite shows `ECONNREFUSED` / 502 for `/api` calls | The backend is not running | Start it; check `curl --noproxy '*' localhost:8080/actuator/health` |
| Backend fails at start-up: `Communications link failure` | MySQL is not running or not yet healthy | `docker compose ps`; `docker compose logs mysql`. First start takes 20–40 s |
| Backend fails: `Schema validation: missing table [...]` | An entity has no Flyway migration (Hibernate runs with `ddl-auto=validate`), **or** a starter that expects its own table was added (for example `spring-modulith-starter-jpa` expects `event_publication`) | Add the migration; do not switch `ddl-auto` |
| `./mvnw verify` fails at `spotless:check` | Java code not formatted | `./mvnw spotless:apply` |
| Strange `ClassNotFoundException`, `Unresolved compilation problem`, or a generated (MapStruct) bean missing at start-up | Stale `target/` output, or VS Code's Java extension writing into `target/classes` during a build | Always `./mvnw -B clean verify`; keep `java.autobuild.enabled` set to `false` (section 3.1) and restart VS Code after changing it |
| `java -version` shows the wrong version | Another JDK on `PATH` or `JAVA_HOME` | Set `JAVA_HOME` as in section 2.4 |
| VS Code Java errors after changing JDK or `pom.xml` | Language server cache | Cmd+Shift+P → "Java: Clean Java Language Server Workspace" |
| Maven shows `401` warnings for Flyway metadata (`flyway-…-private`) | Maven checks a private Redgate repository listed in Flyway's POM | Harmless; the build continues (TD-08) |
| Maven or npm SSL errors (`PKIX path building failed`, `SELF_SIGNED_CERT_IN_CHAIN`) | Corporate network intercepts HTTPS | Import the company root certificate into the JDK trust store and set `npm config set cafile …`, or use a non-corporate network |
| Build passes on Mac but fails in CI with "class not found" | macOS file names are case-insensitive; Linux CI is case-sensitive | Rename with `git mv` in two steps (`Foo.java → Tmp.java → foo.java`) |
| Docker disk full | Old images and volumes | `docker system df`, then `docker system prune` (`docker volume prune` deletes local data) |

---

## 8. Windows and Linux Notes

**Windows 11**

- Install **WSL 2** with Ubuntu (`wsl --install`) and do all development **inside WSL**: JDK, nvm and Git, with the repository in the Linux file system (`~/projects`), not under `C:\`.
- Install **Docker Desktop** with the WSL 2 backend and enable integration for your Ubuntu distribution. Testcontainers needs no extra settings.
- Use VS Code with the **WSL** extension (`ms-vscode-remote.remote-wsl`).

**Linux (Ubuntu/Debian)**

- Install **Docker Engine** and the **Compose plugin** from Docker's official repository; add yourself to the `docker` group (`sudo usermod -aG docker $USER`, then log out and in).
- Install Temurin 21 from the Adoptium apt repository (or SDKMAN!), and nvm as on macOS.
- Testcontainers works without extra configuration.

---

## 9. Project Files That Make the Setup Reproducible

| File | Purpose |
|------|---------|
| `.nvmrc` (repository root) | Pins Node (`26`) for nvm, fnm and CI (`node-version-file`) |
| `backend/mvnw`, `backend/mvnw.cmd`, `backend/.mvn/wrapper/` | Maven Wrapper (Maven 3.10.2) |
| `frontend/.npmrc` | `save-exact=true`, `engine-strict=true` |
| `frontend/package-lock.json` | Exact versions of every npm package, installed with `npm ci` |
| `.editorconfig` | Indentation, line endings and charset for all editors |
| `docker-compose.yml` + `.env.example` | Local MySQL and Redis; ports and passwords from `.env`, which is git-ignored |
| `.vscode/extensions.json`, `.vscode/settings.json` | Recommended extensions and shared settings |
| `.github/workflows/ci.yml` | The same build and tests on GitHub |

The JDK is not pinned by a file (no `.sdkmanrc`, since SDKMAN! is not used); `pom.xml` sets `java.version` 21 and the build fails on an older JDK.

---

## 10. Related Documents

- [technology-stack.md](technology-stack.md)
- [coding-conventions.md](coding-conventions.md)
- [docker-architecture.md](../08-deployment/docker-architecture.md) – local containers
- [ci-pipeline.md](../08-deployment/ci-pipeline.md) – GitHub Actions
