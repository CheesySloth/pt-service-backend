# Installing and setting up Couchbase (macOS, local)

Couchbase holds the exercise library and workout logs. Postgres is already installed, so
this guide also covers creating the two Postgres databases.

We run **one Couchbase install** with a separate bucket and user per environment:

| Environment | Postgres database | Couchbase bucket | App port |
| --- | --- | --- | --- |
| dev | `pt_dev` | `pt_dev` | 8888 |
| stable | `pt_stable` | `pt_stable` | 8889 |

## 1. Install Couchbase Server

Use the free **Community Edition**. Either:

```bash
brew install --cask couchbase-server
```

or download the macOS installer from https://www.couchbase.com/downloads (Server, Community
Edition) and drag **Couchbase Server** into Applications. Check you pick the build for your
Mac (Apple silicon or Intel).

Open **Couchbase Server** from Applications. If macOS blocks it, go to System Settings,
Privacy and Security, and choose Open Anyway. A menu bar icon appears when it is running.

## 2. Create the cluster

1. Open http://localhost:8091 and choose **Setup New Cluster**.
2. Cluster name: `pt-local`. Create an **admin** username and password. Save them in your
   password manager. This is for you, not the app.
3. Accept the terms and choose **Configure Disk, Memory, Services** (not Finish With
   Defaults).
4. Keep services **Data**, **Query** and **Index** ticked. Untick Search, Analytics and
   Eventing to save memory.
5. Set the Data and Index memory quotas small for a laptop, for example 512 MB each.
6. Save and finish. Ignore the sample bucket prompt.

## 3. Create the buckets

In the web console go to **Buckets**, **Add Bucket**, and create two:

- `pt_dev`, memory quota 256 MB, replicas 0 (single node)
- `pt_stable`, memory quota 256 MB, replicas 0

Leave the other options as default. Collections and scopes are added later by the schema
story; the default scope and collection are enough for now.

## 4. Create an application user per bucket

Go to **Security**, **Add User**. Create:

- user `pt_dev`, a strong password, role **Application Access** on bucket `pt_dev`
- user `pt_stable`, a strong password, role **Application Access** on bucket `pt_stable`

(If your edition does not offer Application Access, use **Data Reader** and **Data Writer**
on the bucket, plus **Query Select** if prompted.) Never use the admin account in the app.

## 5. Put the values in the config files

```bash
cp config/dev.env.example config/dev.env
cp config/stable.env.example config/stable.env
```

Edit each file and set `COUCHBASE_USER`, `COUCHBASE_PASSWORD` and the Postgres password.
These files are git-ignored. Never commit them.

## 6. Create the Postgres databases

Run in `psql` as your Postgres superuser (use your own passwords):

```sql
CREATE USER pt_dev WITH PASSWORD 'choose-a-password';
CREATE DATABASE pt_dev OWNER pt_dev;
CREATE USER pt_stable WITH PASSWORD 'choose-another-password';
CREATE DATABASE pt_stable OWNER pt_stable;
```

## 7. Check it works

```bash
curl -s -u pt_dev:YOUR_PASSWORD http://localhost:8091/pools/default/buckets/pt_dev | head -c 200
psql -h localhost -U pt_dev -d pt_dev -c "select 1"
```

You should see bucket JSON and a result of `1`.

## Ports Couchbase uses

8091 web console and REST, 8093 query, 11210 data (what the SDK connects to), 8094+
search and others. Stop other software using them. The app connects with
`couchbase://localhost`.

## Starting, stopping, resetting

- Quit from the menu bar icon to stop; open the app to start.
- Reset dev data: in the console, open Buckets, choose `pt_dev`, Flush (enable flush in the
  bucket settings first). Never flush `pt_stable`.
- Back up stable before risky changes: `cbbackup` is not in Community Edition; use
  `cbbackupmgr` (included) as described in story PT-E01-S30.

## Troubleshooting

- Console does not load: the app is not running, or 8091 is in use (`lsof -i :8091`).
- "Unauthorized" from the app: wrong user or password, or the user lacks access to that
  bucket.
- Slow laptop: lower the Data and Index memory quotas in Settings.

## Next steps

The Java Couchbase SDK (`com.couchbase.client:java-client`) is not yet a dependency. It will
be added to `gradle/libs.versions.toml` when the Couchbase data model story is built.
