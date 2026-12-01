# Statekeeper

Statekeeper is a Clojure Polylith starter built on Grain v2. It includes magic-link sign-in, a status query, and browser-agent support for Starbase dialogs.

## Run locally

You'll need Git, a JDK (21 recommended), the Clojure CLI, and Docker Compose for the local inbox. From the repository root, start Mailpit and the application. The command below also opens a loopback nREPL for provisioning a test account.

```sh
docker compose up -d mailpit
(cd projects/statekeeper && NREPL_PORT=7888 clojure -M:run)
```

Once the app is listening, `curl -fsS http://127.0.0.1:8080/healthcheck` returns `OK`. SQLite stores events in `projects/statekeeper/storage/events.sqlite` with this launch command.

## Try magic-link sign-in

Connect your nREPL client to `127.0.0.1:7888` and provision an address in the running app.

```clojure
(require '[ai.obney.grain.code-agent-tools.interface :as tools])
(tools/invoke-command! {:command/name :user/provision :email-address "you@example.org"})
```

Request a link on the [sign-in page](http://127.0.0.1:8080/auth/sign-in), then open it in the [Mailpit inbox](http://127.0.0.1:8025). Local delivery requires no AWS credentials. To stop, press Ctrl-C in the app terminal and run `docker compose down` to remove the inbox and its messages.

## Configuration

Set `CONFIG=/absolute/path/settings.edn` for an EDN overlay or use environment variables such as `WEBSERVER__HTTP_PORT`. For production sign-in, set `ENV=production`, `AUTH__PUBLIC_ORIGIN` to the public HTTPS origin, and `AUTH__SIGNING_SECRET` to a stable random secret of at least 32 characters. The built-in production sender uses SES and requires a verified `EMAIL__FROM` address and AWS credentials. [Configuration defaults](bases/web-api/resources/config.edn)

## Contributing

Start with the [contributor instructions](AGENTS.md), [test setup](.agents/skills/test/SKILL.md), and [behaviour specification](statekeeper.allium).
