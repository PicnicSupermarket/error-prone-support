#!/usr/bin/env bash

# Installs the toolchain that this repository's build and scripts need: the
# SDKMAN! candidates listed in `.sdkmanrc`, plus the newest Temurin release of
# the `TARGET_JDK` used by `run-full-build.sh`, registered as a Maven
# toolchain. It also lets Maven use the sandbox's credential proxy. Docker
# Sandboxes runs this script inside the sandbox, both when the sandbox is
# created and whenever it starts (see `toolchain.yaml`), so that the toolchain
# follows the checked-out versions. The script refuses to run elsewhere, as it
# modifies the global Git and Maven configuration, and the JDKs' trusted
# certificates.

set -e -u -o pipefail

# Docker Sandboxes' shells load this file, which other environments lack.
if [ ! -f /etc/sandbox-persistent.sh ]; then
  echo 'Error: this script only runs inside a Docker Sandbox.' >&2
  exit 1
fi

REPOSITORY_ROOT="$(git -C "$(dirname "${0}")" rev-parse --show-toplevel)"
SDKMAN_INIT="${HOME}/.sdkman/bin/sdkman-init.sh"
# Only Bash shells of the agent user can load SDKMAN!.
SDKMAN_INIT_LINE='if [ -n "${BASH_VERSION:-}" ] && [ -f "${HOME}/.sdkman/bin/sdkman-init.sh" ]; then . "${HOME}/.sdkman/bin/sdkman-init.sh"; fi'

function warn() {
  echo "Warning: ${1:?Specify a message}" >&2
}

# SDKMAN! reads unset variables, so `nounset` is disabled while it runs.
function sdk_unchecked() {
  set +u
  local status=0
  sdk "${@}" < /dev/null || status="${?}"
  set -u
  return "${status}"
}

function install_target_jdk() {
  local target_jdk
  target_jdk="$(
    sed -n 's/^TARGET_JDK=//p' "${REPOSITORY_ROOT}/run-full-build.sh"
  )"

  local id
  id="$(
    curl -fsS "${SDKMAN_CANDIDATES_API}/candidates/java/${SDKMAN_PLATFORM}/versions/all" \
      | tr ',' '\n' \
      | grep -P "^\Q${target_jdk}\E(?!\d).*-tem$" \
      | sort -V \
      | tail -n 1
  )" || return 1
  sdk_unchecked install java "${id}" || return 1

  mkdir -p "${HOME}/.m2" || return 1
  cat > "${HOME}/.m2/toolchains.xml" << EOF || return 1
<?xml version="1.0" encoding="UTF-8"?>
<toolchains>
  <toolchain>
    <type>jdk</type>
    <provides>
      <version>${target_jdk}</version>
    </provides>
    <configuration>
      <jdkHome>${SDKMAN_CANDIDATES_DIR}/java/${id}</jdkHome>
    </configuration>
  </toolchain>
</toolchains>
EOF
}

if [ ! -f "${SDKMAN_INIT}" ]; then
  curl -fsS 'https://get.sdkman.io?rcupdate=false&ci=true' | bash
fi
set +u
source "${SDKMAN_INIT}"
set -u

# SDKMAN! resumes failed downloads, so an error page saved by an earlier
# attempt would corrupt every later one.
if ! sdk_unchecked flush tmp > /dev/null; then
  warn "could not remove SDKMAN!'s partial downloads."
fi

# This JDK is installed first, so that the `.sdkmanrc` JDK below becomes the
# default.
if ! install_target_jdk; then
  warn "could not install the target JDK of \`run-full-build.sh\`."
fi

# Like Renovate (see `.renovaterc.json`), this assumes that `.sdkmanrc` holds
# only `candidate=version` lines.
while IFS='=' read -r candidate version; do
  if ! sdk_unchecked install "${candidate}" "${version}" \
    || ! sdk_unchecked default "${candidate}" "${version}"; then
    warn "could not install ${candidate} ${version} from \`.sdkmanrc\`."
  fi
done < "${REPOSITORY_ROOT}/.sdkmanrc"

# Only requests through the sandbox's forward proxy receive the GitHub Packages
# token, so Maven must use the proxy settings in `JAVA_TOOL_OPTIONS`, and its
# JDKs must trust the certificate that the proxy presents for that host.
cat > "${HOME}/.mavenrc" << 'EOF'
MAVEN_OPTS="${MAVEN_OPTS:-} -Daether.transport.apache.useSystemProperties=true"
EOF
for jdk in "${SDKMAN_CANDIDATES_DIR}"/java/*/; do
  # The proxy's CA predates the sandbox and survives its restarts, so each JDK
  # only needs to import it once.
  if "${jdk}bin/keytool" -list -cacerts -storepass changeit \
    -alias docker-sandboxes-proxy-ca > /dev/null 2>&1; then
    continue
  fi
  if ! "${jdk}bin/keytool" -importcert -cacerts -storepass changeit -noprompt \
    -alias docker-sandboxes-proxy-ca \
    -file /usr/local/share/ca-certificates/proxy-ca.crt > /dev/null; then
    warn "could not add the sandbox proxy's CA certificate to ${jdk}."
  fi
done

# The sandbox has no SSH access, so Git should fetch from GitHub over HTTPS.
git config --global --replace-all url.https://github.com/.insteadOf \
  git@github.com: '^git@github\.com:$'
git config --global --replace-all url.https://github.com/.insteadOf \
  ssh://git@github.com/ '^ssh://git@github\.com/$'

# All of the agent's shells, including non-interactive ones, load this file.
if ! grep -Fqx "${SDKMAN_INIT_LINE}" /etc/sandbox-persistent.sh; then
  printf '\n%s\n' "${SDKMAN_INIT_LINE}" >> /etc/sandbox-persistent.sh
fi
