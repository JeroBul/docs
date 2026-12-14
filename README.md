# docs

Backend Quarkus pour indexer les fichiers d'un répertoire et les associer à des tags.

## API

- `GET /api/scan` : liste les fichiers non encore indexés.
- `POST /api/files/index-all` : indexe tous les nouveaux fichiers.
- `POST /api/files/index` : indexe une liste `{ "relativePaths": ["documents/a.pdf"] }`.
- `GET /api/files?tag=facture&tag=energie&extension=&page=&size=` : recherche les fichiers correspondant à tous les tags sélectionnés.
- `GET /api/files/{id}` : consulte une entrée.
- `PUT /api/files/{id}/tags` : remplace les tags avec `{ "tags": ["facture", "2026"] }`.
- `DELETE /api/files/{id}` : retire l'entrée de la base, sans supprimer le fichier.
- `GET /api/files/{id}/open` : sert le fichier pour ouverture ou téléchargement.
- `GET /api/tags` : liste les tags.
- `GET /api/tags/related?selected=facture&selected=energie&q=ga` : suggère les tags présents sur les fichiers associés à tous les tags sélectionnés, avec une recherche facultative dans le nom du tag.

La base conserve le chemin relatif, les métadonnées et les tags. Aucun fichier n'est copié ou déplacé. Les fichiers symboliques sont ignorés.

## Développement local

Configurer Java 25 et Maven, puis démarrer PostgreSQL séparément. Variables disponibles :

```text
DB_JDBC_URL=jdbc:postgresql://localhost:5432/docs
DB_USERNAME=docs
DB_PASSWORD=docs
DOCS_DIRECTORY=C:/data/docs
CORS_ORIGINS=http://localhost:5173
```

Puis lancer :

```shell
mvn quarkus:dev
```

Les scripts SQL se trouvent dans `db/init/001-init.sql` et dans `src/main/resources/db/migration/V1__init.sql`.

## Podman

```shell
podman compose up --build
```

Le backend est disponible sur `http://localhost:8080`. PostgreSQL est disponible sur `localhost:5432`. Placez les fichiers à indexer dans `test-files/` avant ou après le démarrage.

Les données PostgreSQL sont conservées dans le volume `postgres-data`.

## Interface Vue

L'interface web se trouve dans `frontend/`. Avec le backend démarré sur le port
8080, lancez le serveur de développement dans un autre terminal :

```shell
cd frontend
npm install
npm run dev
```

Ouvrez ensuite `http://localhost:5173`. Vite transmet les requêtes `/api` au
backend sur `http://localhost:8080`. Pour utiliser une autre adresse de backend,
définissez `API_PROXY_TARGET` avant de lancer Vite.

L'interface permet de rechercher les documents par nom, tag et extension,
d'ouvrir les fichiers, de modifier leurs tags, de scanner le dossier et
d'indexer les nouveaux fichiers sélectionnés ou tous à la fois. Retirer un
document de l'index ne supprime pas le fichier du disque.
