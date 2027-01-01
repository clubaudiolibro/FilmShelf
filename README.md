# FilmShelf

App Android personale per tenere il diario dei film visti: voto da 1 a 10, tag, note,
lista "Da vedere", uscite al cinema in Italia da scorrere a schede, calendario, statistiche e pagine degli attori, con dati da TMDB.

FilmShelf è un fork di [Seenema](https://github.com/Sitavi/Seenema-movie-tracker) di Sitavi
ed è distribuito, come l'originale, sotto la GNU General Public License v3 o successiva
(vedi `LICENSE`).

## Installazione e aggiornamenti

Ogni modifica unita su `main` crea in automatico una nuova Release con il file
`filmshelf.apk`. Si installa e si aggiorna con [Obtainium](https://github.com/ImranR98/Obtainium)
puntandolo a questo repository.

## Build

La GitHub Action `Build APK` firma l'app con la chiave salvata nei Secrets del repository:

- `SIGNING_KEYSTORE`: il keystore PKCS12 in base64
- `SIGNING_PASSWORD`: la sua password (alias `filmshelf`)

Le pull request vengono compilate dalla Action `Check`, che allega un APK di prova.
