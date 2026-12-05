# tienda-devops

API mínima de una tienda (Java 21, sin frameworks) para practicar Docker, Docker Compose y CI/CD con GitHub Actions.

| Ruta | Qué devuelve |
|---|---|
| `GET /` | versión, commit, contenedor que respondió y número de visitas |
| `GET /productos` | productos con su precio con ISV |
| `GET /health` | `UP` si la app y la base de datos están bien |
| `GET /crash` | apaga la app con error (para ver el reinicio automático) |

## Correr

```powershell
# Solo la app (visitas en memoria)
docker build -t tienda:1.0 .
docker run -d -p 8080:8080 --name tienda1 tienda:1.0

# App + PostgreSQL
docker compose up -d --build
```

## Pipeline

Cada push a `main` ejecuta `.github/workflows/ci.yml`: compila, corre las pruebas y, si pasan, publica la imagen en `ghcr.io/<usuario>/tienda-devops`.
