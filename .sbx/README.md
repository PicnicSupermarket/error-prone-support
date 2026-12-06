# Running an agent in Docker Sandboxes

[`sbxenv.yaml`][sbxenv-yaml] runs the [Pi][pi] coding agent on this repository
inside a [Docker Sandboxes][docker-sandboxes] microVM. The agent works on a
private clone, with the JDKs and Maven listed in [`.sdkmanrc`][sdkmanrc], so
it can execute the full [`AGENTS.md`][agents-md] workflow while processing
untrusted input such as pull requests.

Treat everything inside the sandbox as untrusted, including the agent's
claims, its session history and its Git repository, and never paste commands
it suggests into a host shell. Base review decisions only on what the host
controls: the `sbx` proxy and its egress record (`sbx policy log`, which shows
destinations but not data), and Git objects fetched to the host. The agent
holds no real credentials. The proxy adds a read-only GitHub Packages token to
requests for the Picnic Error Prone fork, without exposing it to the sandbox.

## Host setup

Install [`sbx`][sbx-install], then run the following once, on Linux or macOS:

```sh
sbx login
sbx settings set telemetry.disabled true
sbx settings set ssh.agentForwardingEnabled false
sbx settings set browser.enabled false
sbx daemon restart
sbx policy init balanced
sbx secret set github-package-download-token
git clone https://github.com/PicnicSupermarket/error-prone-support.git error-prone-support-sandbox
```

- Use a dedicated clone, as above, and keep nothing personal in it: the agent
  can read all of it, including its Git configuration. Run all `sbx` commands
  below from its root.
- Make sure that `sbx secret ls` lists no `github` secret: it would give the
  agent a GitHub token. So never run `sbx secret set github`,
  `sbx secret import` or a bare `sbx setup`.

## Usage

- `sbx env run --detach sbxenv.yaml` creates or restarts the sandbox, and keeps
  it running while no one is attached. Before it changes anything on the host,
  it shows a plan and asks for approval. Read the plan: an environment file can
  declare host commands, mounts and credential bindings.
- `sbx env run sbxenv.yaml` attaches to the agent's `tmux` session, and starts
  the agent if it is not running.
- `Ctrl-b d` detaches; the agent keeps working.
- `sbx stop <name>` stops the sandbox, which is named after the clone's
  directory, such as `pi-error-prone-support-sandbox`. After the next start,
  Pi's `/resume` command reopens earlier sessions.
- `sbx env rm sbxenv.yaml` removes a stopped sandbox, including any work you
  did not fetch.

Pass the same files to every `sbx env` command. `sbx` applies kits only when
it creates the sandbox, but `cmd` and `env` on every run.

Pi needs a model provider. Store a key for a provider that `sbx` supports,
such as with `sbx secret set anthropic`, or configure one as described below.
Do not use Pi's `/login` command: it stores the credential inside the sandbox.

## Customization

To change how the agent runs, pass a personal environment file after
`sbxenv.yaml`. It cannot be `~/.sbxenv.yaml`, because `sbx` applies that file
only when no file is passed, and with lower priority than this repository's
file. For example, to run Pi through [hyai][hyai] on a HostYourAI router,
create `~/.config/sbx/hyai.sbxenv.yaml`:

```yaml
schemaVersion: "1"
kits:
  - ./kits/hyai
env:
  HYAI_BASE_URL: https://<router-host>/v1
cmd: [sh, -c, 'hyai update; pi update --extensions; exec hyai run pi']
```

And `~/.config/sbx/kits/hyai/hyai.yaml`:

```yaml
# syntax=docker/sandbox-kit:3
schemaVersion: "3"
kind: mixin
displayName: hyai
description: The HostYourAI CLI, and the pi-diff-review extension.
capabilities:
  - type: com.docker.sandbox/network-policy@1
    config:
      install:
        allow: [hostyourai.com:443]
      runtime:
        allow: [hostyourai.com:443, <router-host>:443]
  - type: com.docker.sandbox/lifecycle@1
    config:
      install:
        - command: >-
            npm install -g --allow-remote=root https://hostyourai.com/cli/hyai-code-latest.tgz
            && pi install npm:pi-diff-review
          user: agent
          env: [NPM_CONFIG_PREFIX]
          description: Install hyai and pi-diff-review
```

Store the router key with
`sbx secret set-custom --host <router-host> --env HYAI_API_KEY --value-stdin`,
which reads it from standard input, so that the sandbox only sees a
placeholder. Then pass both files to every `sbx env` command, for example with
a shell function, used as in `pienv run --detach`:

```sh
pienv() {
  local command="${1}"
  shift
  sbx env "${command}" sbxenv.yaml ~/.config/sbx/hyai.sbxenv.yaml "${@}"
}
```

## The GitHub Packages token

Maven resolves the Picnic Error Prone fork from GitHub Packages, which requires
a token even for public packages. Create a fine-grained personal access token
with access to public repositories only. Do not use a classic token, even
though GitHub's documentation asks for one: the proxy adds the token to every
request to `maven.pkg.github.com`, so the agent could read every private
package that the token can. Store it with
`sbx secret set github-package-download-token`, and run that command again to
renew it. Without the token, only builds that use the `error-prone-fork`
profile fail, such as `./run-full-build.sh`.

## Feeding and reviewing work

Feed the agent work by asking it to fetch it, for example with
`git fetch origin pull/<number>/head`. To share a local branch, push it to the
dedicated clone; the agent can then fetch it from `/run/sandbox/source`.

To review the agent's commits, run `git fetch --no-tags sandbox-<name>` on the
host while the sandbox runs, and inspect the result as diffs. Do not check out
the branch in an IDE or run Maven on it before review: both execute code from
the repository. Pay particular attention to changes to:

- `sbxenv.yaml` and `.sbx/`.
- `.mvn/` and the build plugins in `pom.xml` files.
- `.github/`, `*.sh` and `.renovaterc.json`.
- Agent instruction and skill files.

Never start a sandbox from a checkout of the agent's commits, because their
`sbxenv.yaml` and `.sbx/` can declare host commands. To verify the agent's
test results independently, have a sandbox started from reviewed `master`
fetch and build them.

[agents-md]: ../AGENTS.md
[docker-sandboxes]: https://docs.docker.com/ai/sandboxes/
[hyai]: https://hostyourai.com
[pi]: https://pi.dev
[sbx-install]: https://docs.docker.com/ai/sandboxes/install/
[sbxenv-yaml]: ../sbxenv.yaml
[sdkmanrc]: ../.sdkmanrc
