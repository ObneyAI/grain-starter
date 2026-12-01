# Run Statekeeper locally

You'll need Git, a JDK (21 recommended), the Clojure CLI, and Docker Compose for the local inbox. From the repository root, start Mailpit and the application. The command below also opens a loopback nREPL for provisioning a test account.

```sh
docker compose up -d mailpit
(cd projects/statekeeper && NREPL_PORT=7888 clojure -M:run)
```

In a second terminal, once the app is listening, `curl -fsS http://127.0.0.1:8080/healthcheck` returns `OK`. SQLite stores events in `projects/statekeeper/storage/events.sqlite` with this launch command.

## Try magic-link sign-in

Connect your nREPL client to `127.0.0.1:7888` and provision an address in the running app.

```clojure
(require '[ai.obney.grain.code-agent-tools.interface :as tools])
(tools/invoke-command! {:command/name :user/provision :email-address "you@example.org"})
```

Request a link on the [sign-in page](http://127.0.0.1:8080/auth/sign-in), then open it in the [Mailpit inbox](http://127.0.0.1:8025). Local delivery requires no AWS credentials. To stop, press Ctrl-C in the app terminal and run `docker compose down` to remove the inbox and its messages.
