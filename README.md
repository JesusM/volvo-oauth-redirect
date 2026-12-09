# volvo-oauth-redirect

The public pages the Volvo Cars developer portal asks for, served on GitHub Pages for the
VolController app (the app itself lives in a private repository):

- `index.html`: the OAuth redirect page, `https://jesusm.github.io/volvo-oauth-redirect/`. Volvo ID
  sends the user back here after sign-in and the page forwards a well-formed response to the app
  through `com.jesusm.volcontroller://oauth2redirect`. The app checks the `state` against the one it saved.
- `terms/index.html`: the terms and conditions, `https://jesusm.github.io/volvo-oauth-redirect/terms/`.

Register `https://jesusm.github.io/volvo-oauth-redirect/` (with the trailing slash) as the redirect
URI of the app in the Volvo developer portal.
