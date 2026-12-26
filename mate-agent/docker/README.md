# mate-agent-runner Sandbox Container

Builds a hardened, non-root (`uid=10001`) sandbox runner capable of executing
isolated Git worktree builds (`mvn test`, `pnpm typecheck/build`) and optional
ACP outbound CLIs (`claude`, `codex`, `opencode`).

## Build & Run

```bash
docker build -f mate-agent/docker/Dockerfile.runner -t matecloud/agent-runner:dev mate-agent/docker

docker run --rm -it \
  --read-only \
  --cap-drop=ALL \
  --security-opt no-new-privileges \
  --memory=4g --cpus=2 \
  --tmpfs /tmp:rw,noexec,nosuid,size=512m \
  -v /path/to/worktrees:/worktrees:rw \
  matecloud/agent-runner:dev
```
