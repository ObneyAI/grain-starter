# Configure Grain Starter

Grain Starter reads its packaged defaults through yogthos/config. To override a setting, point `CONFIG` at an EDN file or set the corresponding environment variable. For example, `WEBSERVER__HTTP_PORT=8090` changes the HTTP port. [Configuration defaults](../bases/web-api/resources/config.edn)

## Production sign-in

| Environment variable | Value |
| --- | --- |
| `ENV` | `production` |
| `AUTH__PUBLIC_ORIGIN` | The public HTTPS origin used to build sign-in links |
| `AUTH__SIGNING_SECRET` | A stable random secret of at least 32 characters |
| `EMAIL__FROM` | An address verified with Amazon SES when using the built-in production sender |

Supply AWS credentials through the default AWS credential chain when using SES. For a local inbox, follow the [local development guide](local-development.md).
