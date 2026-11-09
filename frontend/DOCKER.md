# Docker: running the frontend

The image builds the SPA (`npm run build`) and serves it with nginx. API calls
go to the same origin (`/api/...`) and nginx proxies them to the backend, so no
CORS setup is needed and the backend address is chosen when the container runs.

Files: `Dockerfile`, `nginx.conf.template`, `.dockerignore`.

## Quick start

```bash
docker build -t jit-observ-front .
docker run -d --name jit-observ-front -p 5173:80 \
  -e BACKEND_URL=http://host.docker.internal:8080 \
  jit-observ-front
```

Open `http://<host-ip>:5173`.

## Ports

`EXPOSE 80` in the Dockerfile is the container's internal port only; it binds
nothing on the host. What is published is what you pass to `-p`:

```bash
-p 5173:80     # host port 5173 -> container port 80
-p 3000:80     # any free host port
```

If the host port is taken, `docker run` fails with `port is already allocated`.
Check with `netstat -ano | findstr :5173` (Windows) or
`ss -ltnp | grep 5173` (Linux).

## BACKEND_URL

Backend origin, no trailing slash. Read when the container starts.

| Where the backend is                 | Value                                        |
|--------------------------------------|----------------------------------------------|
| Same machine as Docker               | `http://host.docker.internal:8080` (default) |
| Another host on the network          | `http://10.0.0.5:8080`                       |
| Container on the same docker network | `http://backend:8080`                        |

`localhost` does **not** work here — inside the container it means the container
itself.

Linux: `host.docker.internal` must be added explicitly

```bash
docker run -d -p 5173:80 \
  --add-host=host.docker.internal:host-gateway \
  -e BACKEND_URL=http://host.docker.internal:8080 \
  jit-observ-front
```

The backend host is resolved once at nginx start-up, so the backend has to be
reachable before the container starts. Changed `BACKEND_URL`? Restart the
container.

## Typical setups for the backend

### Backend outside Docker (on the host, port 8080)

Nothing extra to configure — `host.docker.internal` is the default:

```bash
docker run -d --name jit-observ-front -p 5173:80 jit-observ-front
```

On Linux add `--add-host=host.docker.internal:host-gateway` to that command.
Different port: `-e BACKEND_URL=http://host.docker.internal:9090`.

### Backend in Docker, reachable both from the host and from containers

Publish the backend port, so `localhost:8080` works on the host while the
frontend container keeps using `host.docker.internal:8080`:

```bash
docker run -d --name backend -p 8080:8080 your-backend-image
docker run -d --name jit-observ-front -p 5173:80 jit-observ-front
```

Or use a shared network and address the backend by service name (the backend
then has no published port, so the host cannot reach it):

```bash
docker network create jit
docker run -d --name backend --network jit your-backend-image
docker run -d --name jit-observ-front --network jit -p 5173:80 \
  -e BACKEND_URL=http://backend:8080 jit-observ-front
```

## Without the proxy (backend already public)

The browser then calls the backend directly, and the backend must allow CORS for
the frontend origin:

```bash
docker build --build-arg VITE_API_BASE_URL=http://api.example.com:8080 -t jit-observ-front .
```

## Verifying

```bash
docker ps                                   # container is Up
docker logs jit-observ-front                # "Configuration complete; ready for start up"
curl -I http://localhost:5173/              # 200, HTML
curl -I http://localhost:5173/workspaces/1  # 200 — SPA fallback works
curl -i http://localhost:5173/api/workspaces
```

A `502` on `/api/...` means nginx is fine but the backend is unreachable: check
`BACKEND_URL` and whether the backend is reachable from inside the container.

## Common problems

| Symptom                                             | Cause                                                                                                                                           |
|-----------------------------------------------------|-------------------------------------------------------------------------------------------------------------------------------------------------|
| `502 Bad Gateway` on `/api/*`                       | backend not running / wrong `BACKEND_URL`                                                                                                       |
| `413 Request Entity Too Large` on upload            | body above the 512 MB nginx limit, or the container still runs an image built before `client_max_body_size` was added — rebuild and recreate it |
| `port is already allocated`                         | host port is taken, pick another with `-p`                                                                                                      |
| Blank page, console requests go to `localhost:8080` | image was built with an old `VITE_API_BASE_URL`; rebuild without the build arg                                                                  |
| nginx exits with `host not found in upstream`       | `BACKEND_URL` host does not resolve at start-up                                                                                                 |

## Image versions

Tag every build with an explicit version and keep `latest` as a moving alias, so
you can always go back to a known-good image. Use the `version` from
`package.json` (or a date/git tag — whatever you prefer):

```bash
V=$(node -p "require('./package.json').version")
docker build -t jit-observ-front:$V -t jit-observ-front:latest .
```

```powershell
$V = (Get-Content package.json | ConvertFrom-Json).version
docker build -t jit-observ-front:$V -t jit-observ-front:latest .
```

Run a specific version:

```bash
docker run -d --name jit-observ-front -p 5173:80 \
  -e BACKEND_URL=http://host.docker.internal:8080 \
  jit-observ-front:0.4.0
```

List what is available locally, and roll back:

```bash
docker images jit-observ-front              # versions present on this machine
docker rm -f jit-observ-front
docker run -d --name jit-observ-front -p 5173:80 \
  -e BACKEND_URL=http://host.docker.internal:8080 \
  jit-observ-front:0.3.0                    # previous good build
```

Notes:

- Tags live only on the machine that built them. To move an image to another
  host either build there, or push to a registry (`docker tag ... registry.example.com/jit-observ-front:0.4.0`,
  `docker push ...`).
- If you use compose, pin the version in `image: jit-observ-front:0.4.0`
  instead of `latest`; a pin is also what makes rollback a one-line change.
- Without an explicit tag Docker uses `latest`, and each rebuild silently
  replaces it.

## Updating

```bash
V=$(node -p "require('./package.json').version")
docker build -t jit-observ-front:$V -t jit-observ-front:latest .
docker rm -f jit-observ-front
# then the same docker run, with the new tag or :latest
```

Do not use `--network host`: the container listens on its own port 80, and in
host mode that would take the host's port.
