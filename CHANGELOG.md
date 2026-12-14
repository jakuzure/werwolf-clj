# Changelog

## [0.14.0](https://github.com/jakuzure/werwolf-clj/compare/v0.13.0...v0.14.0) (2026-12-14)


### Features

* say when the table waits on the Spielleiter ([a6680e4](https://github.com/jakuzure/werwolf-clj/commit/a6680e4acc21fed45f1d1ca0b1a7b3e247b3f712))
* show what it takes to condemn somebody ([a398f23](https://github.com/jakuzure/werwolf-clj/commit/a398f23685d73a6d0c6305049ab7174a6bf780e8))


### Bug Fixes

* **client:** count unread chat by time, not by length ([30548cd](https://github.com/jakuzure/werwolf-clj/commit/30548cd1c6adb3f12e3398226bee3841c5765686))
* **client:** keep the stage and the ballot in view on a phone ([bceab47](https://github.com/jakuzure/werwolf-clj/commit/bceab47b1a0f6dd70a0fef27d1e2f015dee1ff94))
* **client:** let the chat follow new messages ([ae01789](https://github.com/jakuzure/werwolf-clj/commit/ae01789bac240289355f9c0b8a6d7c8c1fd8b6cf))
* **client:** say when the sound waits for a tap ([6490abf](https://github.com/jakuzure/werwolf-clj/commit/6490abfcf587cfedbea93b0f30398fb327ef9154))
* **engine:** count a card turned over in setup as revealed ([122947e](https://github.com/jakuzure/werwolf-clj/commit/122947e35df244c78de0f3b38ce801075b14d604))
* **engine:** never hand a rematch seat to a number already issued ([7c802bc](https://github.com/jakuzure/werwolf-clj/commit/7c802bcb554570aac3910b0dd21621697ca1474e))
* **engine:** spare the Seherin a look at her own lover ([edddd77](https://github.com/jakuzure/werwolf-clj/commit/edddd77622f50ee343ed9217c786c939cb327e90))
* notice a dead connection and reconnect at once ([7b790a9](https://github.com/jakuzure/werwolf-clj/commit/7b790a9a6cdb8080597d2c8e8b7a9176dae659c4))
* **server:** boot past a game that fails to load ([5837f99](https://github.com/jakuzure/werwolf-clj/commit/5837f997f8efafc32afbbbfdef96a96c107c0415))
* **server:** let a table resume a game it paused for the night ([807f3e7](https://github.com/jakuzure/werwolf-clj/commit/807f3e73e553075446461498eb667fdeb324e826))
* take one step for one tap on the Spielleiter's button ([6ee03e0](https://github.com/jakuzure/werwolf-clj/commit/6ee03e0fff8986193faa1de98f9583e94e3fe144))
* tell the Hexe whom she poisoned and let her be done ([9c58b0e](https://github.com/jakuzure/werwolf-clj/commit/9c58b0e27ad48c561f91127c38990687330283c9))

## [0.13.0](https://github.com/jakuzure/werwolf-clj/compare/v0.12.0...v0.13.0) (2026-11-16)


### Features

* **bots:** spread the day's votes and let a hopeless ballot move ([533008e](https://github.com/jakuzure/werwolf-clj/commit/533008ea45149f1c9419933bd58359140dea65f5))
* let the Spielleiter choose the table's rules in the lobby ([bcb3079](https://github.com/jakuzure/werwolf-clj/commit/bcb30797da2ae5cab9d4c8f4b93807c41d8a9bba))
* let the Spielleiter set how long the day and each night turn last ([c2bcead](https://github.com/jakuzure/werwolf-clj/commit/c2bcead60c3abeb28275672b56c9bc78b1270b37))
* **metrics:** time the engine, SQLite, fan-out and bot steps ([ba82ce5](https://github.com/jakuzure/werwolf-clj/commit/ba82ce51b88c559a99962b44f329ae6b3678f46e))
* **nix:** back up the event log daily ([beee4a1](https://github.com/jakuzure/werwolf-clj/commit/beee4a1786fa87ed0f18916ba438953d83231df3))
* **server:** delete finished games after a retention period ([091bd73](https://github.com/jakuzure/werwolf-clj/commit/091bd73b01ca43e18797ba619146da76b9c5695d))


### Bug Fixes

* **client:** one answer to whether the game waits on this player ([b78fee7](https://github.com/jakuzure/werwolf-clj/commit/b78fee7fe833faa381af8342633d34b701abafdb))
* let the table read the ballot as the verdict counts it ([b2aff60](https://github.com/jakuzure/werwolf-clj/commit/b2aff6064c47de6989ce80012d9773828b3ffac0))
* **server:** close a game once every person has left it ([43bb538](https://github.com/jakuzure/werwolf-clj/commit/43bb538282d44b800641b659f50135ad9de31fc1))
* **server:** report the database in /health ([efae19a](https://github.com/jakuzure/werwolf-clj/commit/efae19aaa775d4519227d1a98e00668f9d452f3b))
* **ui:** close the morning card rather than going on from it ([6f85a07](https://github.com/jakuzure/werwolf-clj/commit/6f85a0723742b19972df2779750afafd37e9059a))
* **ui:** say what playing along means for the Spielleiter ([615c83f](https://github.com/jakuzure/werwolf-clj/commit/615c83ffa39095e299bc1698cd995efc6a965785))

## [0.12.0](https://github.com/jakuzure/werwolf-clj/compare/v0.11.0...v0.12.0) (2026-11-07)


### Features

* **bots:** stagger the bots and let them reason from what the table saw ([7309e91](https://github.com/jakuzure/werwolf-clj/commit/7309e9110b867dede2226744c9923c9a2676fd15))
* **client:** offer a reload when the served bundle has changed ([aca71d3](https://github.com/jakuzure/werwolf-clj/commit/aca71d364680a97f80b5d645a4d324943e083db8))
* **engine:** let the Spielleiter call each step of a game without a clock ([281ac2b](https://github.com/jakuzure/werwolf-clj/commit/281ac2b341bcdac29217b617a1fd40dbda816b39))
* **engine:** let the wolves change their vote until the pack agrees ([03efe04](https://github.com/jakuzure/werwolf-clj/commit/03efe0427100e954bab31e0686d955afb64b71d7))
* **engine:** show the night's progress to the Spielleiter alone ([8ff1444](https://github.com/jakuzure/werwolf-clj/commit/8ff1444650e02a2cde88d0a5abf4e4fe02c8c862))


### Bug Fixes

* **client:** call the way out of a finished game leaving the room ([35442db](https://github.com/jakuzure/werwolf-clj/commit/35442dba64d29f6feabc4ed3218de7b15ac93e75))
* **engine:** refuse a deal with more of a role than the box holds ([acec6ba](https://github.com/jakuzure/werwolf-clj/commit/acec6ba10f97c2f3d9ea6be6a66ffb86a1e0567f))
* **server:** wait for http-kit to report :stopped before halt returns ([86a888c](https://github.com/jakuzure/werwolf-clj/commit/86a888c6b94c517307ad36ad22074bafa587e29f))

## [0.11.0](https://github.com/jakuzure/werwolf-clj/compare/v0.10.1...v0.11.0) (2026-10-30)


### Features

* group the wolf votes by victim ([3626f5a](https://github.com/jakuzure/werwolf-clj/commit/3626f5a91ba705ede58ee0ca6670b78c54406191))
* **server:** let the bots vote sooner ([3110a89](https://github.com/jakuzure/werwolf-clj/commit/3110a89e88101788e9a9706c45ceebf9c130db0e))
* show the condemned player's role before night falls ([a051703](https://github.com/jakuzure/werwolf-clj/commit/a051703fd2ccec4443130929ecda9aba0ac31e31))


### Bug Fixes

* **ci:** hand the write token to the deps-lock push alone ([3d78f79](https://github.com/jakuzure/werwolf-clj/commit/3d78f79a87f7cffd5bca2abaa9f7efb4ce68c39e))
* **ci:** link a preview to this repository's PR, never a fork's ([cc60458](https://github.com/jakuzure/werwolf-clj/commit/cc60458353aaefb32937005043609463229bdf0e))
* **ci:** push Renovate previews only from Renovate's own runs ([0457e9d](https://github.com/jakuzure/werwolf-clj/commit/0457e9d486e1e457f3fbdf050450ad48976e7859))
* **client:** load the voice module by script tag ([ef5e170](https://github.com/jakuzure/werwolf-clj/commit/ef5e1700ad2dadb733e8e140cceb4cbceaf65ef6))
* **engine:** count only living ballots ([ee352fe](https://github.com/jakuzure/werwolf-clj/commit/ee352feeb1b4a32811146bb32e62341d89362856))
* **engine:** end the game once the Weißer Werwolf lets his night go by ([38331f7](https://github.com/jakuzure/werwolf-clj/commit/38331f718a1dd18af9cee3f57a3eaf1203fe9ffe))
* **engine:** settle the dawn queue before deciding the winner ([6716042](https://github.com/jakuzure/werwolf-clj/commit/67160427485f999ae36909d7a6826fd1d170a1f1))
* **engine:** validate GM overrides like player commands ([db6db60](https://github.com/jakuzure/werwolf-clj/commit/db6db60fea209fa18db6e30dcf8171ba54c37f37))
* exit on OutOfMemoryError so the server is restarted ([6105634](https://github.com/jakuzure/werwolf-clj/commit/61056346f3aeadab5c208735f0078a5e8ebd71a4))
* **nix:** send security headers from Caddy ([f324b51](https://github.com/jakuzure/werwolf-clj/commit/f324b5162b7b202bf598411bb04b98ceb0dcbc07))
* **previews:** run preview pods as nobody ([#115](https://github.com/jakuzure/werwolf-clj/issues/115)) ([edcd305](https://github.com/jakuzure/werwolf-clj/commit/edcd30597b69ac5767030f9669ea39bcde4b49cd))
* **previews:** run preview pods without capabilities ([#114](https://github.com/jakuzure/werwolf-clj/issues/114)) ([5e53c43](https://github.com/jakuzure/werwolf-clj/commit/5e53c4343e36b162f3c57fa1012244fec5b139da))
* **proto:** answer a malformed message with a few paths, not every schema ([6cec9f6](https://github.com/jakuzure/werwolf-clj/commit/6cec9f6b55c3a95ce875da4890194c506a3a767d))
* **server:** bound frames, rooms and sockets ([e23566f](https://github.com/jakuzure/werwolf-clj/commit/e23566f6c2086e68dd7f11a7fc0527d3552c7c80))
* **server:** cap sockets per client and let idle ones make room ([6a3cbfb](https://github.com/jakuzure/werwolf-clj/commit/6a3cbfb3f534d06273be4bacf37a9d6f397fc685))
* **server:** close a socket that sends faster than a person can ([8ac6459](https://github.com/jakuzure/werwolf-clj/commit/8ac6459c05505e645dcec41d895db6fa4222dc81))
* **server:** count only the protocol's own message types ([44d8c43](https://github.com/jakuzure/werwolf-clj/commit/44d8c43d64673d6852e316057a093dcf8ee4e705))
* **server:** let go of a socket that closed before its seat was made ([426012d](https://github.com/jakuzure/werwolf-clj/commit/426012dc7ff86ce0e7116868af902d2f7851c13a))
* **server:** wait for the server to stop before halt returns ([9a4bee1](https://github.com/jakuzure/werwolf-clj/commit/9a4bee10487a4ddb2327d34bf81a1a4b1561e046))

## [0.10.1](https://github.com/jakuzure/werwolf-clj/compare/v0.10.0...v0.10.1) (2026-10-27)


### Bug Fixes

* **nix:** list the sqlite-jdbc jar into a file before grepping it ([5dedd82](https://github.com/jakuzure/werwolf-clj/commit/5dedd82ffe1fe0c4435ff8710c73ffc5201e6950))
* **room:** never write back a room that is no longer there ([270544c](https://github.com/jakuzure/werwolf-clj/commit/270544c1b6b235b731c2b0dfaa77b4038d0a1397))

## [0.10.0](https://github.com/jakuzure/werwolf-clj/compare/v0.9.0...v0.10.0) (2026-10-21)


### Features

* **engine:** a bot decides from its own view ([431dd25](https://github.com/jakuzure/werwolf-clj/commit/431dd250ba5caf675b92189767e51d513ce6cfbe))
* **engine:** a seat can be a bot, and the engine issues seat numbers ([8794b99](https://github.com/jakuzure/werwolf-clj/commit/8794b99e827aa379dc711d9e79ce7879fae9b97f))
* **engine:** the host seats a bot from the lobby ([42ed8fb](https://github.com/jakuzure/werwolf-clj/commit/42ed8fbd607151c55c43ed69d574cf4a01ae175c))
* **server:** the clock plays the bots ([6aa6820](https://github.com/jakuzure/werwolf-clj/commit/6aa682010edb63cffb8ab4651660fc5f416f53c1))
* **ui:** add bots from the lobby ([878a658](https://github.com/jakuzure/werwolf-clj/commit/878a6587bcc8565dada83dfdccd453b4a3edf546))


### Bug Fixes

* **server:** a bot's floor counts from the human's return, and each offer gets its own delay ([949ebd1](https://github.com/jakuzure/werwolf-clj/commit/949ebd17f03ab5106b81b964e44ad4511c8a90f7))

## [0.9.0](https://github.com/jakuzure/werwolf-clj/compare/v0.8.0...v0.9.0) (2026-10-21)


### Features

* **client:** keep the screen awake during a game ([a6bfe01](https://github.com/jakuzure/werwolf-clj/commit/a6bfe01502f89e7a15a3bfb2c817b3d6cad4d347))
* **engine:** two wolves from six players ([2bea8f5](https://github.com/jakuzure/werwolf-clj/commit/2bea8f5dbaf05a0790b74d88301abf898c6fbfad))


### Bug Fixes

* **nix:** let Caddy wait for a slow app instead of answering 503 ([910b9b0](https://github.com/jakuzure/werwolf-clj/commit/910b9b07ea257ddb2f216ecf74de7fad669671d6))
* **previews:** answer 404 for closed PRs instead of logging a failed upstream lookup ([a69097b](https://github.com/jakuzure/werwolf-clj/commit/a69097b57bc78f85ca7436736339c18265b0a25b))

## [0.8.0](https://github.com/jakuzure/werwolf-clj/compare/v0.7.0...v0.8.0) (2026-10-19)


### Features

* Prometheus metrics, a NixOS option and a Grafana dashboard ([84ed4b7](https://github.com/jakuzure/werwolf-clj/commit/84ed4b7edf277fde604ed030215abef0289b96c3))
* the village votes on the first day too, as Düsterwald does ([ba45504](https://github.com/jakuzure/werwolf-clj/commit/ba45504066cf49c070eea0ceaec391b87e733f07))
* **ui:** a QR code of the invitation link in the lobby ([a977089](https://github.com/jakuzure/werwolf-clj/commit/a977089b715f202c0a59cd37dc40b37bd7d19707))
* **ui:** a top bar with the phase, your card and the clock ([e4cc532](https://github.com/jakuzure/werwolf-clj/commit/e4cc532307fc0d343dda348d60383cb4924ed36f))
* **ui:** make a move where the question is asked, with fewer taps ([cd71cb5](https://github.com/jakuzure/werwolf-clj/commit/cd71cb52096fad08115ecda55d3a960179772b44))
* **ui:** tabs on a phone, three columns on a wide screen ([41137b7](https://github.com/jakuzure/werwolf-clj/commit/41137b776baee80c77969aad851a7730b233ff09))
* **ui:** the lobby in the game's frame, with a link to invite people ([b7a127b](https://github.com/jakuzure/werwolf-clj/commit/b7a127bbc2d80ca65caec65b4e41274c4107cdf1))
* **ui:** what the QA game suggested beyond its bugs ([0a0b03e](https://github.com/jakuzure/werwolf-clj/commit/0a0b03ea8eff7b82ef89743e65a7fa34db8a64c1))


### Bug Fixes

* allow sqlite-jdbc's native access on JDK 25 ([5641e1d](https://github.com/jakuzure/werwolf-clj/commit/5641e1da5ebaf2d6c5902571dd8133b74b286f12))
* **build:** regenerate deps-lock.json with the pinned clj-nix ([5f28f5a](https://github.com/jakuzure/werwolf-clj/commit/5f28f5abf321dcfdc5a93b9ffceca889f68fe4d8))
* **client:** a seat from an earlier visit that is gone goes quietly ([e018655](https://github.com/jakuzure/werwolf-clj/commit/e018655586e5eb98633ef45dce956516bae6ffac))
* give the first day's talk its own clock, not the election's ([47e35ce](https://github.com/jakuzure/werwolf-clj/commit/47e35ce34144d41b38b9b5d16b3f2db70d2e6982))
* **i18n:** one word for the Spielleiter, and no sentence said twice ([f4d85d8](https://github.com/jakuzure/werwolf-clj/commit/f4d85d834945e7c92fc96557fcb472c729f0ab5c))
* **ui:** confirm a killing move where you made it ([fc8c93c](https://github.com/jakuzure/werwolf-clj/commit/fc8c93c1a92c6e39f94fb17499aecd8829ae34f3))
* **ui:** every death told once, and day one reads plainly ([6e3b744](https://github.com/jakuzure/werwolf-clj/commit/6e3b744d3aa4f5d348c9edcec77db3f98b408195))
* **ui:** tell the Hexe the wolves' victim up front, and reword day one ([b7bc833](https://github.com/jakuzure/werwolf-clj/commit/b7bc833a7916ac1e246042e1efd65d285f9811fe))
* what the QA games with every role found broken ([07eaab6](https://github.com/jakuzure/werwolf-clj/commit/07eaab6ee46c8d15b1341b80b687b7282fcea16a))

## [0.7.0](https://github.com/jakuzure/werwolf-clj/compare/v0.6.0...v0.7.0) (2026-10-18)


### Features

* keep the table's record across the games of a room ([547161d](https://github.com/jakuzure/werwolf-clj/commit/547161d51e71b9f385e4d9f787a76a950591921c))
* **ui:** ask before a move that kills ([098c375](https://github.com/jakuzure/werwolf-clj/commit/098c37523c78560a16bff2a9aafd1d161f26a70f))
* **ui:** show the day's vote as bars towards the majority ([13cf752](https://github.com/jakuzure/werwolf-clj/commit/13cf7523945dc9609315a2545b89c6d1a07e8638))
* **ui:** show the night's order, and let the sleeping sleep ([b9e1538](https://github.com/jakuzure/werwolf-clj/commit/b9e1538d8cd20285b55b2cdafad692f5636a24b6))
* **ui:** tell the morning once, and tell a player when it is their turn ([ed808dc](https://github.com/jakuzure/werwolf-clj/commit/ed808dceae43477b10f6087714fcb7409cf50968))


### Bug Fixes

* **ui:** keep only what a glance cannot tell on the player cards ([41e7761](https://github.com/jakuzure/werwolf-clj/commit/41e776186eb4145daf1da4ad4fa1700870a47d31))

## [0.6.0](https://github.com/jakuzure/werwolf-clj/compare/v0.5.0...v0.6.0) (2026-10-17)


### Features

* explain the game and its roles on the start page ([05dec7c](https://github.com/jakuzure/werwolf-clj/commit/05dec7ca8d74697205f799e8d4181b12a59f744f))
* let the host deal the same table again after a game ([6a6b214](https://github.com/jakuzure/werwolf-clj/commit/6a6b2144fde50ac4bc5a3f89d6836fb1e16bc2d9))
* make the day one open ballot that needs a majority ([299df26](https://github.com/jakuzure/werwolf-clj/commit/299df264fdd47d444ceed985f360c6c397e47896))
* the first round as in Düsterwald, without a guess on day 1 ([e64e97f](https://github.com/jakuzure/werwolf-clj/commit/e64e97f2abba99d1f2b0ee74bc677969920484c6))


### Bug Fixes

* refuse to begin the night on a deal that is no game ([30136c9](https://github.com/jakuzure/werwolf-clj/commit/30136c97f200b1f3e88fb4dd424e3c11c9202122))
* the Hexe sleeps through a first night without a kill ([780284b](https://github.com/jakuzure/werwolf-clj/commit/780284b1a0227ea557c9b768f6d470a6190fd673))
* **ui:** keep the Spielleiter on the board once the game has begun ([b3e17c4](https://github.com/jakuzure/werwolf-clj/commit/b3e17c44015adc1fdb3a141e2dd4a658bcaeede2))
* **ui:** show a player's initial, not their seat number ([286f1c6](https://github.com/jakuzure/werwolf-clj/commit/286f1c6ccdb7101bb44b004e3988030c45dcdd09))
* **ui:** switch the language on the landing page without an error ([c3821fc](https://github.com/jakuzure/werwolf-clj/commit/c3821fc7133568311c81c657b8cabed897f50a73))

## [0.5.0](https://github.com/jakuzure/werwolf-clj/compare/v0.4.0...v0.5.0) (2026-10-13)


### Features

* preview every PR on lain ([566ec01](https://github.com/jakuzure/werwolf-clj/commit/566ec01bf738306ffcabb24200f49afe26dd108e))
* preview every PR on lain ([4f39663](https://github.com/jakuzure/werwolf-clj/commit/4f39663950835b9126f778488eaa499466157c2d))
* **previews:** preview Renovate's PRs too ([3b037ab](https://github.com/jakuzure/werwolf-clj/commit/3b037abcc710638b223442573f87097202e581f5))
* **previews:** prune preview images no container uses ([4633c7e](https://github.com/jakuzure/werwolf-clj/commit/4633c7ea1aabc7d0e1943d52aef35d0c2ab023b4))
* **previews:** size previews at 200Mi, with the heap capped ([3686752](https://github.com/jakuzure/werwolf-clj/commit/3686752ef1135ccf7b566a202ddcfdb1a380daab))
* **previews:** size previews at 200Mi, with the heap capped to fit ([6a067a4](https://github.com/jakuzure/werwolf-clj/commit/6a067a47dab2d4c147f53213e46f78ef9654d4cb))
* **ui:** show the Spielleiter who still has to act, and a way past them ([b2f0420](https://github.com/jakuzure/werwolf-clj/commit/b2f04204846afca55913fcbe01631e8d8da7b6d8))


### Bug Fixes

* **previews:** keep the image config out of the mounted closure ([cbcc1ee](https://github.com/jakuzure/werwolf-clj/commit/cbcc1eedd20548a6ab96ae2380572d6ad571d943))
* **previews:** keep the image config out of the mounted closure ([1adfcfb](https://github.com/jakuzure/werwolf-clj/commit/1adfcfbe96a75ae12edeb3b736c98d313e6854f1))
* **renovate:** match the shadow-cljs jar by its Maven name ([3005dbe](https://github.com/jakuzure/werwolf-clj/commit/3005dbe084d017d310738d3912ab60432a5f018f))
* **ui:** the Spielleitung powers are never your turn ([215c33f](https://github.com/jakuzure/werwolf-clj/commit/215c33ffbc97b32909648f6fadb163ac594b26d2))

## [0.4.0](https://github.com/jakuzure/werwolf-clj/compare/v0.3.0...v0.4.0) (2026-10-12)


### Features

* install the game on the home screen ([fb437da](https://github.com/jakuzure/werwolf-clj/commit/fb437da7f9df8768d60843cecab246eeb075e476))
* keep the game going when the Spielleiter goes missing ([01212e1](https://github.com/jakuzure/werwolf-clj/commit/01212e11f07f35b28e1f215986e3a6f8978ed67e))
* let the host remove players from the lobby ([16b67fb](https://github.com/jakuzure/werwolf-clj/commit/16b67fbdbdf62bd7d64df5b1d6cc580857dda6ad))
* let the Spielleiter choose the roles ([ac8024a](https://github.com/jakuzure/werwolf-clj/commit/ac8024ab659a06a22d3ba5eb5d2620a32a939c48))
* optional password for rooms ([8d9a4a3](https://github.com/jakuzure/werwolf-clj/commit/8d9a4a36ed1cc0b569b15aba5cdbaead18e84bc1))
* show a recap of the whole game at the end ([628991a](https://github.com/jakuzure/werwolf-clj/commit/628991a69dcf855f4a1b6dff50bc1ee46878f3a7))
* **ui:** chime on every device when night falls or day breaks ([db8786d](https://github.com/jakuzure/werwolf-clj/commit/db8786d4a9ca0f93e576dbb07161000f2db4d4b7))
* **ui:** make the phase readable at a glance ([40bc524](https://github.com/jakuzure/werwolf-clj/commit/40bc524922fbe80ed6f513d836da7080df15656d))
* **ui:** make the phase readable at a glance ([8d3e513](https://github.com/jakuzure/werwolf-clj/commit/8d3e5132c61eca3311535fbb86a33b9b2cae9fd0))
* **voice:** show who is already in the call ([5e70715](https://github.com/jakuzure/werwolf-clj/commit/5e707159674b028c14f97c3991d24c2b4a960c79))


### Bug Fixes

* **deps:** update react monorepo to v19 ([7baf2c7](https://github.com/jakuzure/werwolf-clj/commit/7baf2c74696bc8116c2cf68c614abaa01695e991))
* **deps:** update react monorepo to v19 ([4a4b12c](https://github.com/jakuzure/werwolf-clj/commit/4a4b12c223316d65ec311eb382684e5c073e2ff7))
* **i18n:** say the game is most fun from five players ([083d7ac](https://github.com/jakuzure/werwolf-clj/commit/083d7ac35505d676a72283784c3192861a2afae1))
* **server:** retire abandoned games instead of reloading them forever ([0d1a3a1](https://github.com/jakuzure/werwolf-clj/commit/0d1a3a1d6b33bc118596ca5e1c42c40a0858a143))
* **ui:** fold the Chronik by default and lift the board ([88e70ca](https://github.com/jakuzure/werwolf-clj/commit/88e70ca7294139675540a1a19e8ade7a34eca67b))
* **ui:** tidy the role selection ([edc7321](https://github.com/jakuzure/werwolf-clj/commit/edc73214db082a35ce53da105ba3c1de4a8ea65f))

## [0.3.0](https://github.com/jakuzure/werwolf-clj/compare/v0.2.0...v0.3.0) (2026-10-12)


### Features

* **engine:** narrated mode with a Spielleiter seat, setup step and clock switch ([fb1cd1c](https://github.com/jakuzure/werwolf-clj/commit/fb1cd1cdca7b56d3e98d29752485ec9f32afe9cb))
* narrated mode with a Spielleiter seat, setup step and table switches ([3f80372](https://github.com/jakuzure/werwolf-clj/commit/3f80372125c6495e6e58ee9cf0fab9dd9e194dda))
* show the app version on the start screen ([9f41146](https://github.com/jakuzure/werwolf-clj/commit/9f411467eedfbc4f89d648ddb8e891817c903fc3))
* show the build commit next to the version ([c35cecb](https://github.com/jakuzure/werwolf-clj/commit/c35cecbe51e4ee830ab3202206c2b6f8bf007865))
* **ui:** confirm before leaving a round ([260b7bc](https://github.com/jakuzure/werwolf-clj/commit/260b7bcd29b0b38048f4dc779a0560a0811d4065))
* **ui:** Spielleiter seat, setup step and table switches in the client ([11671b9](https://github.com/jakuzure/werwolf-clj/commit/11671b9ef3ffb24ccc0afc3f9a37feca6385bca4))
* **voice:** play a cue when somebody leaves the call ([c8122b6](https://github.com/jakuzure/werwolf-clj/commit/c8122b613299b4b4b6f440ea333948c574dac3bf))


### Bug Fixes

* **http:** deploys show up without a hard reload ([e4c09a6](https://github.com/jakuzure/werwolf-clj/commit/e4c09a6c7fcd97ae2c7a4a329dca462155ad600b))
* **lobby:** free the page on leave and make joining idempotent ([7f3f25e](https://github.com/jakuzure/werwolf-clj/commit/7f3f25e5596215396645335b72663299abcc981c))
* show the build commit as plain text, not a link ([87420c2](https://github.com/jakuzure/werwolf-clj/commit/87420c291224ed839e7a803bea405fb44f0af7ff))

## [0.2.0](https://github.com/jakuzure/werwolf-clj/compare/v0.1.0...v0.2.0) (2026-10-11)


### Features

* the game is now called Werwölfe von Finsterbach ([0e68316](https://github.com/jakuzure/werwolf-clj/commit/0e68316e662ac956f80cd99fd7fc050db144140f))
