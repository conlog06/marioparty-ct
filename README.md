# 🎲 Minecraft Party – CrafterTeam (Paper 26.3)

Brettspiel-Modus wie Mario Party: Würfeln, über das Brett laufen, Münzen sammeln, **Sterne kaufen** – und nach jeder Runde ein **Minigame**.
Alle CrafterTeam-Modi stecken als Mini-Version mit drin (Cookies, Zombies, HideAndSeek, MissileWars) plus klassische Party-Games.
Eigene Menü-Texturen, Icons und Sounds über das mitgelieferte Resourcepack. Anbindung an LobbySystem und BungeeSystem.

**Download:** [Releases → latest](https://github.com/conlog06/marioparty-ct/releases/latest) (wird bei jedem Push auf `main` gebaut)

## Installation
1. `MarioParty-x.jar` in `plugins/` des Party-Servers legen (Java 21+, Paper 26.3) und starten.
2. Alles wird automatisch gebaut: Wartebereich, Spielbretter und Minigame-Arenen (Welt `marioparty`, leer/void).
3. `resource-pack.host.public-address` (IP/Domain des Servers) eintragen – oder das Pack auf mc-packs.net hochladen und `resource-pack.url` + `sha1` setzen.
4. Optional: eigener Wartebereich mit `/mp setlobby`, Lobby-Server in `network.lobby-server`.

## Ablauf
1. **Wartebereich** – Figur (Farbe) wählen, über Brett und Rundenzahl (10/15/20) abstimmen. Start ab 2 Spielern (45 s, voll: 10 s).
2. **Brett** wird gebaut, Reihenfolge ausgelost, alle starten mit 10 Münzen.
3. **Zug:** Item aus der Tasche benutzen (optional) → Würfel (1–10, Animation über dem Kopf) → Feld für Feld laufen.
   Beim Vorbeilaufen: **Stern** (20 Münzen) und **Shop**.
4. **Nach jeder Runde ein Minigame** – Platz 1: 10 Münzen, Platz 2: 6, Platz 3: 4 …
5. **Letzte 5 Runden = Endspurt:** blaue/rote Felder zählen doppelt.
6. **Ende:** 3 Bonussterne (Minigame-Star, Lauf-Star, Glückspilz-Star), dann Siegerehrung mit Feuerwerk.
   Gewinner = meiste Sterne, bei Gleichstand meiste Münzen. Danach geht's zurück in den Wartebereich.

## Spielbretter
| Brett | Felder | Stil |
|---|---|---|
| Pilzwald | 32 | Gras, Bäume, Riesenpilze |
| Wüstentempel | 28 | Sand, Kakteen, Sandsteinsäulen |
| Eisgipfel | 28 | Schnee, Tannen, Eisspitzen |

## Felder
| Feld | Wirkung |
|---|---|
| 🟦 Blau | +3 Münzen (Endspurt +6) |
| 🟥 Rot | −3 Münzen (Endspurt −6) |
| 🟩 Ereignis `?` | Glücksrad: Münzregen, Pech, Platztausch, Spendabel, Geschenk, Sternensturm, Rückenwind, Robin Hood |
| 🟧 Shop | Items kaufen (auch beim Vorbeilaufen) |
| ⬛ Duell `⚔` | Gegner wählen, 1-gegen-1-Minigame um je 10 Münzen Einsatz |
| ★ Stern | wandert nach jedem Kauf weiter |

## Items (max. 3, eins pro Zug)
| Item | Preis | Wirkung |
|---|---|---|
| Doppelwürfel | 8 | zwei Würfel |
| Dreifachwürfel | 15 | drei Würfel |
| Turbopilz | 6 | +3 Felder |
| Goldener Würfel | 18 | Augenzahl selbst wählen |
| Diebeshandschuh | 12 | bis zu 10 Münzen stehlen |
| Warp-Röhre | 20 | direkt vor den Stern |

## Minigames
| Minigame | Typ | Duell |
|---|---|---|
| Spleef | Last Man Standing, Schaufel + Schneebälle | ✔ |
| TNT-Run | 3 Ebenen, Boden verschwindet | |
| Sumo | Rückstoß-Stock, Plattform schrumpft | ✔ |
| Heiße Kartoffel | TNT per Schlag weitergeben | ✔ |
| Parkour-Rennen | zufälliger Parcours mit Checkpoints | |
| Farbenrausch | BlockParty – immer schneller | |
| **Keksklicker** (Mini-Cookies) | 15 s klicken, Goldkekse +10 | ✔ |
| **Zombie-Ansturm** (Mini-Zombies) | Wellen, Brutes, Tod = −3 | |
| **Versteckspiel** (Mini-HideAndSeek) | Hider werden zu Blöcken | |
| **Raketenregen** (Mini-MissileWars) | TNT-Raketen von der Seite und von oben | ✔ |

Einzelne Minigames lassen sich mit `disabled-minigames` in der Config abschalten.

## Befehle
| Befehl | Recht |
|---|---|
| `/mp stats [Spieler]`, `/mp top [wins\|stars\|games\|minigame-wins]`, `/mp minigames` | – |
| `/mp start` · `/mp stop` | `marioparty.admin` |
| `/mp test <minigame>` – Minigame im Wartebereich testen | `marioparty.admin` |
| `/mp setlobby` · `/mp resetlobby` · `/mp reload` | `marioparty.admin` |
| Countdown auf 10 s beim Beitreten | `marioparty.vipstart` |

## Ränge, Tab-Liste & Chat
- **Ränge** wie im ganzen Netzwerk: LuckPerms (Prefix, Suffix, Gewichtung, Meta `name-color`), sonst die `ranks.json` des LobbySystems bzw. dessen Standard-Ränge (Owner … Spieler, Rechte `lobbysystem.rank.*`). Einstellbar mit `ranks.source`.
- **Tab-Liste:** Figurfarbe ■ + Rang-Prefix + Name in Rangfarbe + Clantag (BungeeSystem). Im Spiel dahinter ★ Sterne und ● Münzen, sortiert nach Platzierung; Zuschauer grau ganz unten. Im Wartebereich nach Rang sortiert.
- **Header/Footer** für Wartebereich, Spiel und Zuschauer mit Platzhaltern wie `{round}`, `{board}`, `{turn}`, `{place}`, `{stars}`, `{coins}`, `{rank}`, `{ping}` – anpassbar unter `tablist.*`.
- **Nametags** mit Rang-Prefix, im Spiel in Figurfarbe. **Chat** mit Figurfarbe, Rang-Prefix, Rangfarbe und Clantag (`chat.format`).

## Netzwerk
- **LobbySystem** (gleicher Server, Modus `game`): Status WAITING/INGAME für Navigator & NPC, Coins/XP, Stats (`game: marioparty`).
  Ohne LobbySystem landen Coins und Stats lokal in `stats.yml`.
- **BungeeSystem:** „Zur Lobby“ per BungeeCord-Connect auf `network.lobby-server`. Freunde/Party/Ban laufen über den Proxy.

## Resourcepack
Gebaut mit `tools/build_pack.py` (Pillow, NumPy, ffmpeg) → `src/main/resources/marioparty-pack.zip`.
- **GUI-Hintergründe** für Shop, Stern, Figur, Tasche, Abstimmung, Duell, Rangliste, Goldwürfel und Info (Font-Trick, `marioparty:gui`)
- **22 Icons** (Würfel, Items, Stern, Münze, Tasche …) als Item-Modelle `marioparty:*`
- **12 Sounds** (Würfel, Münzen, Stern, Schritte, Minigame-Jingles)

Wer das Pack ablehnt, bekommt Vanilla-Menüs, Vanilla-Items und Vanilla-Sounds – nie fehlende Texturen.
