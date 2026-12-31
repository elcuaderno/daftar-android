<div align="center">
   <h1>Daftar for Android</h1>
   <img alt="GitHub Actions Workflow Status" src="https://img.shields.io/github/actions/workflow/status/elcuaderno/daftar-android/ci.yaml?style=for-the-badge&logo=github">
   <img alt="License" src="https://img.shields.io/github/license/elcuaderno/daftar-android?style=for-the-badge">
</div>

## Introduction

Daftar for Android keeps an [Obsidian](https://obsidian.md) vault that is kept in a Git repository on the phone. It syncs the vault's Markdown straight from GitHub, over the REST API or Git over SSH, with no server in between and no account, and renders it the way Obsidian does, including the parts plain CommonMark gets wrong. It is the phone of [Daftar for Linux](https://github.com/elcuaderno/daftar-linux) and [Daftar for macOS](https://github.com/elcuaderno/daftar-mac), and keeps their rules for links, tasks and settings.

Reading comes first: the app works offline, opens where you left each note, and has Home, Tasks, Notes and Search a tap away. It also writes: an editor with live preview and a format bar, new notes from the vault's templates, a properties form, and the quick writes that are worse to postpone (ticking a task off, adding one, moving one to another day, capturing a thought). Each change is a commit, and nothing is offered unless the credential can push.

## Status

All seven milestones are implemented, and the app has been running against a real vault — roughly 2,300 notes — on a real device. It is used daily by one person on one phone, which is the honest scope of the field testing behind it.

## Features

- **Offline-first** — the vault lives on the device, so everything works with no connection
- **Incremental sync** — a refresh with nothing upstream costs a single HTTP request, and a renamed note transfers no bytes at all
- **Markdown-only by default** — images are fetched on demand, so a default install is a fraction of the repository's size
- **Obsidian flavour** — `[[wikilinks]]` with Obsidian's own resolution rules, callouts, `==highlight==`, wiki-embeds, tables, task lists, footnotes (`[^1]` and inline `^[…]`) that open where they are cited, block references — `[[Note#^id]]` scrolls to the block and `![[Note#^id]]` embeds just it — and `[[Note#Chapter#Section]]` heading paths, and the inline HTML notes use for formatting — `<mark>`, `<b>`, `<i>`, `<del>`, `<kbd>` — drawn as that formatting rather than dropped
- **Tags** — inline `#tags` and nested `#parent/child` ones, and those in front matter; tap one for every note carrying it, or browse the vault's tag tree
- **Properties and aliases** — front matter shown as a foldable Properties block, and edited as a form where the vault can be written (a row per property with a control for its type, rename, remove and add, every line it did not change kept byte for byte, and refused when the front matter changed meanwhile); a note's `aliases` answer to `[[links]]` and the quick switcher
- **A note's history** — the commits that changed it, across renames, the note as it was at one, and restoring it as an ordinary write the next commit keeps
- **Backlinks, unlinked mentions, an outline and a connections graph** for every note — the graph is one hop as a ring, or two to four hops or the whole vault laid out by force, each top folder in its own colour and each note sized by its links; pinch, drag, and tap a dot to open its note; or read it as a list of names, which is also how a screen reader and a keyboard get through it
- **A link to a note not there yet** makes it — the sheet a tap on such a link opens has a button that creates the note, empty, in the folder the link names or beside the note that holds it, as a click does on the Mac, and opens it
- **Link previews** — tap a `[[link]]` to see where it goes before going; hold one to read the note it points at — or just the section its heading names, or the block its `^id` names — in a sheet, with buttons to open it here or in a new tab. A hold anywhere else still looks the word up in the dictionary. A link that would open an app no note is expected to call shows its whole address and asks first
- **Find in note**, and notes that resume where you left them
- **How long it reads** — the outline sheet opens with the note's words and its reading time at 220 words a minute, counted over what is read rather than its front matter or code, as the Mac's bar above a note says it
- **Made for reading** — fold a section shut from its heading, as Obsidian's reading view does, and the note remembers its folds; the bar slides away as you read down and back on the first scroll up; a hairline under it says how far through the note you are; the screen can be kept on while a note is open; and folding, ticking and pinching are felt as well as seen
- **Notes that open folded** — a vault of long reference notes can ask, with `folded = true` under `[reader]` in the `.daftar.toml` at its root, for its notes to open as their own table of contents: every section shut, and each shut heading saying under it how its text begins and how much it holds (`How the text begins… · 240 words · 3 sections`). Opening one shows its text and its own headings, still shut. Settings › Reading decides for this phone: as the vault says, always or never. A note you fold or open yourself is kept as you left it, and a note opened at a heading or where it was being read opens the sections that hold the place. The note's file is never changed. Daftar for Linux and the Mac follow the same rules
- **A home page** — where the app opens and where a phone lands with no note open, and the pane beside the list on a tablet until a note is picked: a picture of your own filling the screen, the time and date, a greeting, a search field, the notes read last, bookmarks and a quote. It replaces Obsidian's Beautitab new tab and follows that plugin's settings in the vault; the picture is chosen in Settings › Reading with the system's photo picker, and kept as a small copy in the app
- **Tabs you can swipe between**, and a note's title that travels from the row you tapped into the bar above the page, and pictures that grow out of their place in the note
- **Updated since you read** — the notes that changed upstream since you last opened them, at the top of the browser and marked wherever they are listed; the phone's own edits do not count
- **Four places in the bar** — Home, Tasks, Notes and Search, as Daftar for Linux and the Mac order theirs ([the redesign](https://github.com/elcuaderno/daftar-linux/blob/main/docs/specs/redesign.md)); Home carries the files drawer at the start of its bar, the calendar's agenda and Settings' gear at the end (Home's Today card already shows the day's meetings), and the Home tab a badge of what is overdue and due today. The drawer lists the places first: Now (Inbox, Today, Upcoming, each with its count), Work (Tasks, Epics), the vault's areas, then the open tabs, bookmarks, recent notes and the folder, and Settings at its foot; `[sidebar] hidden` in the vault's `.daftar.toml` hides its rows
- **Areas and the focus** — a vault's `.daftar.toml` names its areas (`[areas.<id>]`: a client, the job search, personal life) by their task notes and folders. A row of FilterChips under the Tasks segments, the drawer's Areas rows and each narrowed page's chip set and clear the focus, kept on the phone per vault; Today, Upcoming, Ready, Waiting, the board and Epics then show that area's tasks only, and a list the focus empties says so with Clear focus
- **Inbox** — the items of `Scratchpad.md` (or the note `scratchpad.note` names), newest heading first, from Home's Inbox card, the drawer and `daftar://open?path=inbox`; each item on one line without its list marks; a row opens the note in the editor at the item's first line, where it is moved or rewritten by hand
- **Upcoming** — the open tasks of the next seven days, a group a day, those due before those only scheduled; from the Upcoming card on Home, an empty Ready list and `daftar://open?path=upcoming`. `daftar://open?path=<place>` opens any place the three apps name (`today`, `ready`, `waiting`, `board`, `epics`, …); a place the phone has not built yet opens Today and says so
- **A creation menu** — the button at the bottom end of Home and Notes opens to Capture, New task, New note and Today's note; New note asks for a name in the folder being looked at, starts it with that folder's template when the vault names one, and opens it in the editor. A vault that cannot be written offers only Today's note, and only when it is there
- **A new task in one line** — New task is a sheet with one field: `Call Sara tomorrow p2 @hatchup every week` is read into the text, ⏳ (or 📅 after `due` or `by`), the priority (`p1` highest to `p5` lowest), the repeat rule and the area, whose first task file the task goes in. Each part shows as a chip before the task is saved, and a tap on a chip keeps its words as text. Done on the keyboard adds the task and keeps the sheet open for the next; Details shows the file's section and the created and scheduled days ([the spec](https://github.com/elcuaderno/daftar-linux/blob/main/docs/specs/quick-add.md)). The words read are English
- **Pages that say why they are empty** — an empty Today, Ready, Waiting, Upcoming, board, Epics, search or new vault says why in a title and a line, with one button for the likely next step (Show upcoming, New task, New epic note, Show all notes, Show closed, a new note of the name searched for), in the same words Daftar for Linux and the Mac use
- **A files drawer** on Home and in the note screen — filter by name, the tabs already open, the last few notes, and the folder this one sits in
- **Home screen widgets** — the day's tasks as Today lists them and then those that slipped, and the notes you were last reading; when the vault can be written to, each task on the tasks widget has a box that ticks it and, when its day has come, a `+1` that moves it to tomorrow; the trackers asked for today, a check ticked from its box; and the shopping list under its headings, a tap on a row ticking it and a second taking it back, with a `+` that adds to it. A widget follows its notes as they change, and shows them with the app lock on too: the home screen is outside it
- **Pinned notes on the home screen** — pin a note from its menu and it sits in a widget as a card, its first lines as plain text, a tap away; a list, or two columns when the widget is wide
- **One note as a widget of its own** — a sticky note: the whole of one note, scrolling, from any vault; placed from the note's menu or picked from the launcher's widget list
- **A quote a day** — a widget bound to a note of `[!quote]` callouts shows one of them, the same all day and a different one tomorrow, with the closing `— Author` line set under it; a tap shows the next, and the title opens the note
- **Settings by group** — App (General, Appearance, Reading, Editor, Notifications, Capture, Privacy) and This Vault (Vaults, Sync, Tasks, Calendar, Files, Home, Concepts), with a search over every setting's title, section, page, key and other words for it; a result opens its page at the setting
- **See-through widgets** — Settings › Appearance › Widget background makes every widget's background solid, 75 %, 50 %, 25 % or clear, so the wallpaper shows through behind the text
- **Paste as Markdown** — a capture keeps the headings, emphasis, links, lists, quotes, code and tables of rich text from a web page or a document, pasted with the capture's own button or shared into it; a code editor's coloured lines and plain text stay as they are. A page shared with its title arrives as `[Title](url)`, and a URL on its own as `<url>`
- **Quick Settings tiles** — capture a thought, or open the journal, from the panel you swipe down; the capture opens over the lock screen without the unlock, and shows nothing of the vault or the clipboard while the phone is locked
- **A search bar** — Material 3's search bar on the Search tab, with this vault's last eight searches under it before anything is typed (a search is kept when the keyboard's Search is pressed or a result is opened; Clear forgets them)
- **Full-text search** over the whole vault with ranked results and highlighted excerpts — notes that say the words side by side first, then those with the words near each other, then the rest — and Obsidian's operators: `"an exact phrase"`, `-word` to leave notes out, `path:Folder` to look in one folder. Persian is found whichever keyboard wrote it: Arabic and Persian forms of the same letter, Persian and ASCII digits, and the zero-width non-joiner all match, and results are shown in the note's own letters
- **Folder notes** — a folder's `X/X.md` is its landing page, with the folder's contents beside it
- **Tasks** — Ready, Waiting, the board and Epics as one segmented control, the view kept across launches; drag a board card by its grip to another column, the board scrolling when the card is held at its side; swipe a row towards the end to complete it and towards the start to push it to tomorrow, with an optional daily summary; hold one to move it to today when it is not there, or push it to tomorrow, the weekend, next week or any day, or postpone it by a day, two, three, a week, two weeks or a month as the Tasks plugin does — on from its own date, or from today when that has passed — with undo, or to be reminded of it at a time — kept on the phone, not written into the note, marked with a bell, and ticked or put off an hour from the notification
- **Tonight's read** — `[tonight]` in the vault's `.daftar.toml` names folders of notes and how long one may be; the home page shows one of them each night, with the minutes it takes and a button for another, and a notification rule with `tonight = true` rings with it at a time you choose. Every device names the same note
- **Review late tasks** — the slipped and overdue tasks one at a time, oldest first, each with its answers under the thumb: Done, Today, This week (the lightest of the next six days, worked out again after each answer), Pick a day, Someday, Cancel with a reason, and Skip, every one with Undo. Then the week ahead by day, with its meetings and their hours, and a star for up to three priorities. From Today's Slipped head and the drawer; nothing is stored, so the next review starts at what is left ([the spec](https://github.com/elcuaderno/daftar-linux/blob/main/docs/specs/guided-review.md))
- **Trackers** — `[trackers.<id>]` in the vault's `.daftar.toml` names a note and a line, and one tap writes that line for today: a check, a number with its unit, or a text from its chips. On Home, on Today and on a widget (a check is ticked there, the others open at their field); the Trackers page shows five weeks as a grid or 90 days as a line, and a tap on a day logs that day. The note is the only store. A notification rule with `tracker` rings when the day has no entry ([the spec](https://github.com/elcuaderno/daftar-linux/blob/main/docs/specs/trackers.md))
- **Dates Ahead** — `[expires:: 2030-02-10 Residence card]` or `[yearly:: 1990-05-04 Birthday]` anywhere in a note, or `expires` and `yearly` in its front matter, puts the day on one page: what expired, then the months to come, with how far each is. The note draws the field as a small calendar whose tooltip says the day, Today says one that is near, and a notification rule with `ahead` rings the chosen numbers of days before ([the spec](https://github.com/elcuaderno/daftar-linux/blob/main/docs/specs/dates-ahead.md))
- **Shopping List** — one note, named by `shopping.note`, as a list for the shop: tall rows ticked anywhere, struck through where they stand until the page is closed, the add field at the top, what was bought before a tap away, and the screen kept on. A chip under the field says which heading of the note, a shop most often, what is added goes under, and offers the others and a new one; holding a row moves it to another. From the drawer and a launcher shortcut, both there only when the vault names the note. A list shared from another app, such as one written to oneself in a chat, goes on it from the share sheet: its items one a line to look over first, the shop, and which are on the list already. It has a widget too, and its items are in none of the lists of tasks, only in a query of a note that asks for them ([the spec](https://github.com/elcuaderno/daftar-linux/blob/main/docs/specs/shopping-list.md))
- **Notification rules** — `[notifications.rules.<id>]` in the vault's `.daftar.toml` names a note, a heading in moment.js format and a time; at that time each day, after a sync, a note with no heading for today rings a notification that opens it, as a food diary's `### 25 Nov 2026 · Wednesday`
- **Today** — a screen of its own, from Home's Today card, the drawer and `daftar://open?path=today`, in four parts: the day's meetings and timeline (with calendars chosen drawn from the phone's calendars there and then, else from the week note in `Calendar/`), Do today (the overdue with how many days late, the due and the in progress, each task once), the job search's next booked event (`job_next` of a note with `job_stage`), and the slipped and waiting tasks, five at a time; holding a task of another day offers Today first. The + on its bar adds a task for today. `[today] layout = "full"` in the vault's `.daftar.toml` (Settings › Tasks › Today) draws each part as a card of its own. Home's Today card shows the counts, the next meeting with Join, the first three tasks to tick and the next job event
- **Job Search** — every note with a `job_stage` is an application, listed by stage in a search's order (applied, screening, interviewing, offer, accepted, then a stage the order does not know), each section with its count and the closed stages folded into one row. A card shows the company, its stage as a coloured chip, when the next booked event is (`Today, 14:00`, `In 3 days`, `Passed` in red) and what it is, and `Quiet N days` when nothing in a going note is dated within the vault's `quiet_days`. A tap opens the note; a hold or the card's menu offers the other stages as chips and writes the note's `job_stage` line as the Properties form does, refused when the stage on disk changed. From the drawer, Today's job part and `daftar://open?path=job-search`
- **Plan the day** — the day's meetings in their area's colour with the area's badge, the focus dimming the other areas' meetings, and a line of chips with each area's booked time against its hours. **Plan day** in the timeline's header places Do today's tasks into the free time, in priority order and inside each area's hours, and shows the plan in a sheet: a length for each task, a box to leave one out, Postpone for a task that does not fit, then Apply, which writes `14:00-15:00` at the start of each task's text, with Undo. A held task with a time has **Clear time**. Settings › Calendar › **Block planned tasks in calendars** keeps each planned task as a private busy event in its area's `block_calendar`, from today to 7 days on, and never touches another event ([the spec](https://github.com/elcuaderno/daftar-linux/blob/main/docs/specs/day-planning.md)).
- **Undo** — a tick, a status, a postpone, a board drop, the task form, a new task, Sort Tasks and an epic's move say what they did in a snackbar with Undo, which puts back the lines the edit wrote, byte for byte, only while they are still there: a note changed since (by a sync, by hand) is left alone and the snackbar says so. An edit still in the queue is taken out of it, so nothing is sent, unless an edit queued after it on the same note was made on top of it; then the Undo is queued behind it. Switching the vault forgets what could be taken back
- **Tasks queries** — a note's ` ```tasks ` block is answered from the index, the way the Tasks plugin answers it: `not done`, `has reason` and `reason includes`, `status.name is` and `status.type is`, dates (`due before tomorrow`, `scheduled this week`, `happens in 2026-10-01 2026-10-31`), `path`, `folder`, `filename`, `heading`, `description` and `tags`, `AND`/`OR`/`NOT`, `sort by`, `group by` and `limit`, `{{query.file.path}}`, and the everyday part of `filter by function` and `group by function` — `task.status.type`, `task.status.name`, `task.reason`, `task.file.filenameWithoutExtension`, `task.heading`, `===`, `&&`, `!`, `[…].includes(…)`, `? :` — read without a JavaScript engine. Each task opens its note and ticks where the vault can be written to. A line it does not cover — a priority, a start date — is said under the list rather than quietly dropped
- **Bases** — Obsidian's `.base` files drawn as tables, cards and lists: `![[x.base]]`, `![[x.base#View]]` and ` ```base ` blocks in a note, each view a tab, with the filters, formulas, sorting, grouping and limits read as Obsidian reads them, and front matter typed by the vault's own `types.json`. A `table`, `cards` or `list` view is drawn as Obsidian draws it: cards in a grid of the view's `cardSize`, with a cover from its `image` property (a picture in the vault, one on the web, or a colour) at its `imageFit` and `imageAspectRatio`, and a list bulleted, numbered or bare, its values after the name or each on its own line under it; any other type is a table. A filter that cannot be read is said above the view rather than quietly dropped, and a name opens its note. A `[[x.base]]` link, the file in the browser, the drawer or a folder note's contents, or its name typed in the drawer's switcher opens the base in a sheet
- **Today's note** — the Daily notes plugin's folder and date format, read from the vault, behind a button in the browser and a launcher shortcut. Weekly, monthly and yearly formats are understood as such, and a periodic note has arrows to the previous and next one that exist, and to the same week — or day, or month — in earlier years
- **`obsidian://` links** — `open` and `search` links from other apps are followed in the vault they name, matched by its name here or its repository's
- **Reasons and custom statuses** — a task's statuses are the vault's own, read from the Tasks plugin's settings (`.obsidian/plugins/obsidian-tasks-plugin/data.json`), so `[r]` "In Review" is under way as `[/]` is, sits in the board's In Progress column and is named on its card. A task can carry why it was cancelled or what it is waiting on as `[reason:: …]` before its dates; it is shown after the text with a speech balloon, asked for whenever a task is cancelled, can be written or cleared from a board card's menu, and comes off whenever the status changes. Daftar for Linux and the Mac follow the same rules
- **Work items** — epics, IDs, dependencies and waiting, as [the shared spec](https://github.com/elcuaderno/daftar-linux/blob/main/docs/specs/work-items.md) sets out. A task can say whom it waits for (`[waiting:: Amir]`) and which epic it is in (`[epic:: [[Launch]]]`); a status of the type `ON_HOLD` is open but not under way, and the board shows it in a Waiting column that asks whom first. A task waits on others by their `🆔` in its `⛔` (Blocked by… in a held task's menu gives the blocker an ID when it has none), and a row shows `👤` whom it waits for, `🔒` what blocks it (a tap opens the blocker) and its epic. Beside Today, Ready lists what can be done now and Waiting what waits on someone. An epic is a note with `type: epic`: its tasks are those that name it, sit under a heading that is a link to it, or are written in it, and the Epics board (the drawer, the tasks' bar, `daftar://open?path=epics`) shows each by its `status` with its progress, and moves it by that one line. An epic's note opens with its summary and open tasks above it. Queries understand `is blocked`, `has epic`, `waiting includes …`, `group by epic` and the rest
- **Several vaults** — separate, each with its own files, index, search and tasks
- **Attachments** — PDFs and pictures shown in place, zoomable (a GIF plays, an SVG takes the page's theme); everything else opens in whatever app handles it
- **Export as PDF** — a note printed to A4 for someone who does not read markdown: the title, folder and day it changed at the head, the day of the export and page numbers at the foot, headings, justified paragraphs, code on grey, callouts in their colours, tasks with their status and dates, the vault's pictures, and Persian right to left
- **Pictures from the web, only when asked** — with the setting off, a picture a note takes from another site is a placeholder naming the site until it is tapped, so opening a note tells no one
- **What's new** — once, after an update, the release's own notes
- **In the system file picker** — each vault is a place of its own in Android's picker, so any app's upload or attach button can reach a note or an attachment; read-only, with image thumbnails and the notes you read last under Recent; `.git` and `.obsidian` stay out of it
- **App lock** — a fingerprint or the screen lock when the app opens and after a minute away; locked, it covers the page and any sheet or dialog that was open, shows nothing in the recent apps list and, unless asked otherwise, the file picker stops seeing the vaults fifteen minutes after the app was left
- **Addresses, phone numbers and emails** written as plain text in a note are links: to the maps app, the dialer, a new email; every address a note mentions is also listed under *Places in this note*
- **Read aloud** — a note read by the phone's voice, a paragraph at a time, each in its own language where the phone has a Persian voice; the page follows along, and a notification can stop it from anywhere
- **English dictionary** — hold a finger on a word in a note, or pick *Define* from the text-selection menu in any app, for its meanings, examples and synonyms; inflections find their word ("mice" is mouse). Open English WordNet, bundled, so it works with no signal and no word leaves the phone
- **The vault's own bookmarks** — Obsidian's Bookmarks plugin, groups and all, at the top of the browser and in the files drawer: a note, a heading in one, a folder or a saved search
- **The vault's own icons** — the assignments from the [Iconic](https://github.com/gfxholo/iconic) plugin, glyphs and colours included
- **Tablets and landscape** — the note beside the list it was picked from on an expanded window, held to a comfortable reading width (narrow, comfortable or full), and a navigation rail in place of the bottom bar; a tap on the page — not on a link, a box or a picture — hides the bars, the rail and the system bars for full-screen reading, and the next tap brings them back (a setting turns it off)
- **Right-to-left support**, detected per block rather than declared — in the note, and in every list that shows a line taken out of one
- **Writing** — an editor with live preview and a format bar, a note started from one of the vault's templates, and the quick writes: tick a task off, add one, move one to another day, capture a thought, sort a note's tasks — each a commit, and offered only where the credential can actually push
- **A read-only vault** — a clone can be made read-only in Settings: it is pulled by fast-forward and never written, and says so by its name. See [A read-only vault](#a-read-only-vault)
- **Settings from the vault** — the vault's `.daftar.toml` can carry some of the app's settings, so a new phone is set up by its first sync. See [Settings from the vault](#settings-from-the-vault)
- **Open Knowledge Format** — a note whose front matter has a `type` is a concept: its trust tier, status and staleness are shown with its properties, a deprecated or stale one says so above its text, and Markdown links resolve as OKF says. See [Open Knowledge Format](#open-knowledge-format)
- **A note's own actions** — a toolbar at the bottom, under the thumb, that leaves with a scroll down and comes back with a scroll up: the outline, Find, the backlinks with their count, Edit and More; the rest behind More in four groups: Write (add a task, sort tasks, properties), Note (places, history, the graph, read aloud), Share (share, copy the note's link, export as PDF) and Home screen (pin, widget). Sync is the Notes tab's and the pull to refresh's
- **Sort tasks** — from a note's menu, the done and cancelled tasks of each section move above the open ones, sub-items with their parent, as the vault's `task-sorter` plugin does on the desk
- **New note from a template** — in the browser, a button makes a note in the folder being looked at from a template in the folder the core Templates plugin names in `.obsidian/templates.json`, filling `{{title}}`, `{{date}}`, `{{time}}` and `{{date:FORMAT}}` with the plugin's own formats, and opens it; a note already there is never written over

## Requirements

- JDK 17 — AGP 9 requires it and rejects anything newer
- Android SDK platform `android-37.2` and build-tools `37.0.0`
- [`just`](https://github.com/casey/just)

On a fresh machine:

```bash
just sdk        # installs the command-line tools, platform, build-tools and accepts licences
just doctor     # confirms the toolchain is usable
```

Then point Gradle at the SDK:

```bash
echo "sdk.dir=$ANDROID_HOME" > local.properties
```

## Building

```bash
just build      # debug apk
just install    # install on the connected device
just run        # install and launch
just test       # unit tests
just lint       # ktlint + android lint
just ci         # everything CI runs
```

The debug build is `me.parham1995.notes.debug`, shown as "Daftar Debug", and installs beside a release build, so trying a change never touches the copy holding the vault, the token and the SSH key.

## The first screen

With no vault yet, the app asks: **See a demo**, or **Connect your own vault**. The demo is [`elcuaderno/muestra`](https://github.com/elcuaderno/muestra), a public repository of invented notes. It is read without an account or a token, nothing in it can be changed from the phone, and it is removed like any vault, in Settings › Vaults.

## Configuration

The app is told which repository to read at runtime — nothing about the vault is compiled in.

| Setting | Meaning |
| --- | --- |
| Repositories | One or more, each with an owner, a name and a branch |
| Folder | Where a repository appears in the tree. The first mounts at the root |
| Sync method | Per repository: `REST` (default), with a token unless the repository is public, or `git over SSH` with an on-device key |
| Access token | A GitHub fine-grained personal access token (REST only). A public repository is read without one |
| Images | `on demand` (default), `prefetch on Wi-Fi`, or `never` |
| Background sync | Off, or every 1/3/6/12/24 hours, optionally Wi-Fi only |
| Daily task summary | Off by default; a single notification counting what is overdue and due |
| Commit as | The name and email phone-made commits are attributed to. Blank disables writing |
| Scratchpad | Where a captured thought lands, and in which vault |

### Access token

A public repository is read without a token. GitHub then allows sixty requests an hour for each address on the internet, which is enough for a small vault and not for a large one: a first sync takes one request a note, and a larger one stops at the limit and goes on when GitHub allows it.

A private vault needs a token, and so does writing. Create a [fine-grained personal access token](https://github.com/settings/personal-access-tokens/new) and give it as little as possible:

- **Resource owner** — the user or organisation that owns the vault
- **Repository access** — *Only select repositories*, and pick just the vault
- **Permissions** — **Contents: Read-only**. `Metadata: Read-only` is added automatically. Nothing else is needed, and nothing else should be granted.

Grant **Contents: Read and write** instead only if you want the writing described below; with read-only the app asks GitHub, is told it cannot push, and leaves every checkbox inert rather than failing at the commit.

The token is held in a `DataStore` encrypted with an AES-256-GCM key that lives in the AndroidKeyStore and never leaves the device. It is never written to the build, to logs, or to this repository.

Fine-grained tokens expire after a year at most, so expect to replace it; the app has a distinct "token expired" state so the reason is obvious when it happens.

## How sync works

The first sync reads the repository tree at `HEAD`, keeps the markdown blobs, and writes them to the device — ~2,000 files is a few minutes and it resumes cleanly if interrupted.

Afterwards each refresh asks only whether `HEAD` moved, using an `ETag`. If it did not, that is the entire sync: one request, and with a token a `304` does not even count against the rate limit. If it did, a single compare call returns exactly what changed, including renames, which cost nothing to apply because the content is unchanged.

Images are recorded but not downloaded, so the default install carries the markdown alone. They are fetched individually when a note that embeds one is opened, and cached after that.

### Several vaults

Each repository is a vault of its own: its own files, its own index, its own search, its own tasks. A `[[wikilink]]` resolves inside the vault that wrote it and nowhere else. The browser switches between them.

They were mounted as folders inside one tree once, which made every table work untouched and made the app wrong — a document archive appeared inside the notes, and search mixed two things with nothing to do with each other.

A vault's name is for reading and can be changed; storage is keyed by its id, so renaming one does not move its files.

**A key per vault, not one for all of them.** GitHub allows a deploy key on exactly one repository — registering the same public line a second time is refused outright — so the app generates one key per vault and Settings lists them separately. The alternative, a key on the account rather than the repository, would be one key and would also grant write access to everything the account can reach, which is a poor trade for something that only reads.

An access token has no such limit: a fine-grained token can name several repositories at once, so REST is the lighter option when you read a few of them.

A repository that fails to sync does not stop the others, and its error is shown against it rather than as the vault's.

### git over SSH

The alternative transport, chosen in Settings. The key is generated on the device and its private half never leaves; the public line is added to the repository as a deploy key — **read-only unless you want the writing above**, in which case tick write access when you register it — so nothing expires and nothing secret is ever copied between machines.

The trade is size. Git cannot fetch a subset of paths — there is no sparse-checkout or partial clone in JGit — so this is the full history and every attachment, where the REST transport takes the markdown alone. The clone is shallow, which helps but does not close the gap. REST remains the default.

### A read-only vault

Not every phone that reads a vault should change it. A vault synced over SSH is a clone, and **Settings › Vaults** has a Git card for each: a **Read-only** switch and the clone's **Address**. Both are in the clone's own git config (`daftar.readonly`, `remote.<name>.url`), never committed, as [the spec](https://github.com/elcuaderno/daftar-linux/blob/main/docs/specs/read-only-vault.md) that Daftar for Linux and the Mac share says.

- **Sync is a pull.** A read-only clone is fetched and fast-forwarded. Nothing is committed, pushed, stashed or reset, and the key is not even asked whether it may push. A clone that has commits or changes of its own fails with the files named and is left exactly as it was. The clone here is one commit deep, so "fast-forward" means it still stands on the commit it last pulled.
- **Every write is refused**, at the one place the app writes and before the file is read: a tick, a new task, a capture, a new note, a property, a restore, and the week notes of the phone's calendar.
- **It says so.** A "Read-only" badge sits by the vault's name in the browser, Sync is called Pull and answers "Pulled" or "Up to date", the note's writing actions are shown but off, and a task's box says "This vault is read-only." the first time it is tapped in a note.
- **A key that cannot write** is named on the same card, with a button that makes the vault read-only.
- **The address** is how a clone moves to another remote. It is trimmed, an empty one is refused, and nothing is fetched until the next sync. Host keys are pinned to GitHub's, so the new address has to be on GitHub.

A vault synced over REST has no repository under it, so it has none of these settings. The clone's key and author stay where they were, under **SSH keys** and **Writing**; `core.sshCommand` is for a `git` that runs the system's `ssh`, which this app does not.

### Settings from the vault

The settings are kept in the repository. The `.daftar.toml` at the vault's root holds the app's settings beside what the vault says of itself (`[reader]`, `[agents]`), and **a setting changed in the app is written to that file**, through the app's ordinary vault write: one key's line changes, the comments and every other byte stay, and the change is committed, pushed and read by the other devices. [The spec](https://github.com/elcuaderno/daftar-linux/blob/main/docs/specs/vault-config.md) is shared with Daftar for Linux and the Mac.

- **The vault's value is used in place of the phone's own**, and the `[android]` table of the file over its shared sections. `[linux]` and `[macos]` are never read here.
- **A change goes to the vault being read**: the one the browser, search and the tasks show, and the first vault when none was chosen. With no vault, it goes to the phone.
- **The phone keeps a change** when the vault is read-only or cannot be written, when the key is declined, and when the value is one a vault may not hold (pictures from the web turned on). Such a change of a key the vault sets holds until the next sync reads the settings again.
- **Hold a setting** for **Keep on This Device**, which declines its key and keeps the value in use on the phone, and for **Follow the Vault**, which follows it again. **Settings › Vaults › Settings from the vault** has the same choices in one list, and one switch that declines all of them.
- **A pinch is one commit.** A pinch in a note, and the choices of text size, line spacing, line width and widget background, are shown at once and written once, when the value has been still for two seconds.
- **The desktops' sync timer is not the phone's.** The shared `git.sync_interval` is the computers' timer of commit, pull and push; the phone neither reads nor writes it, and keeps its background refresh in `android.git.sync_interval`.
- A repository never chooses a program to run, a file outside the vault or what leaves the phone: the keys are a list, and a key not on it is ignored.

The shared keys this app has a setting for, written in the spec's unit when the value can be said in it exactly:

| Key | Here |
| --- | --- |
| `appearance.theme` | the theme |
| `appearance.text_size` | the text size, as a scale of the desktop's 14; a scale that is no whole size is `android.appearance.text_scale` |
| `appearance.text_width` | the line width: 0 is the whole window; the narrow and the comfortable one are `android.appearance.line_width` |
| `appearance.block_width` | how far a table, a code block, a diagram, display math or a picture alone on its line may grow past the line width, in em of the text size (60 by default, 0 keeps them inside it); only a window wider than the line width has room for it; read, there is no control for it here |
| `appearance.remote_images` | pictures from the web; a vault can only turn them off |
| `appearance.fold_sections` | whether notes open folded |
| `appearance.dark_palette` | the dark theme's colours: `naz`, `naz-soft` (its colour strength capped), `carbon` or `nitido-noche` (high contrast) |
| `appearance.light_palette` | the light theme's colours: `daylight`, `albero` or `nitido` (high contrast) |
| `editor.live_preview` | whether the editor draws a note as it reads: marks hidden until the caret is in them, a task's box, the date chips |
| `editor.format_bar` | whether the editor shows its format bar over the keyboard for a selection |
| `git.name`, `git.email` | the author of a commit, where the app's own is empty; read, never written |
| `notifications.digest`, `notifications.digest_time` | the daily digest and its hour |
| `notifications.rules.<id>`: `note`, `heading`, `at`, `title`, `message` | a notification when a note has no heading for today; read, never written; `note` must be a path in the vault |
| `capture.target` | the scratchpad's path, when it is a note's path |
| `files.hidden`, `files.show_hidden` | the files left out of the lists; the switch writes the app's four names or none, and where the vault's list is one a person wrote, it writes `android.files.hidden` and leaves that list as it is |
| `home.image` | the home page's picture, a file in the vault; read, never written, since the app's own picker takes a photo from outside the vault |
| `calendar.working_day` | the working day the timeline counts free time in, `HH:MM-HH:MM`, over the app's own whole hours; read, never written |
| `tasks.default_scheduled` | how many days after today a new task's ⏳ starts at, 0 for none; the app gives three when the vault does not say; read, never written |
| `[areas.<id>]` | the vault's areas (`name`, `tasks`, `folders`, `jobs`, `icon`, `color`, `order`), and what gives a meeting its area (`calendars`, `organizers`, `titles`), the area's hours (`hours`, `days`) and the calendar its blocks go to (`block_calendar`), read from the shared section only; read, never written |
| `plan.length`, `plan.buffer`, `plan.step` | Plan Day: a task's length when it has none of its own, the minutes left free after a meeting, and the step a planned start is a multiple of; read, never written |
| `calendar.block` | Settings › Calendar › Block planned tasks in calendars; this phone alone writes the calendars, so a change goes to `[android]` |
| `calendar.block_title` | the title of every block, `Busy` when the vault does not say; read, never written |
| `sidebar.hidden` | the drawer's rows the vault hides: place ids, and areas as `area:<id>`; read, never written |
| `today.layout` | `full` draws each part of Today as a card of its own; the switch under Settings › Tasks › Today writes it |
| `notifications.digest_filter` | Tasks query lines the daily digest counts a task by; read, never written |
| `notifications.rules.<id>`: `days`, `query`, `quiet_days` | a rule only on some days; a rule that rings when a Tasks query has open tasks; a rule that rings when a note has not changed for that many days (its last commit, else the file's time) |
| `notifications.rules.<id>`: `tonight` | a rule that rings with the note to read tonight |
| `notifications.rules.<id>`: `tracker`, `ahead` | a rule that rings when a tracker asked for today has no entry; a rule that rings when a marked day is exactly one of these numbers of days away (`["60", "14", "1"]`) |
| `trackers.<id>`: `name`, `note`, `heading`, `kind`, `unit`, `options`, `line`, `days`, `order` | a log kept in a note, one line for a day; read, never written |
| `ahead.months` | how many months Dates Ahead lists, 1 to 120, 12 when the vault does not say; read, never written |
| `shopping.note` | the shopping list's note; read, never written |
| `tonight.folders`, `tonight.exclude`, `tonight.min_words`, `tonight.max_words` | tonight's read: the folders its notes come from, what is left out of them, and how many words one may have; read, never written |
| `tasks.statuses.<id>.category` | how far along a status is, `backlog` … `canceled`, which counts and queries read; read, never written |
| `work.epic_statuses`, `work.epic_closed`, `work.reason_max`, `work.archive_folder`, `work.archive_after_days`, `work.tasks_folder` | the epics' statuses and which close one; the rest are `daftar-cli`'s, read and kept; read, never written |
| `folders."<folder>"`: `direction`, `folded`, `template` | the notes of a folder: set right to left or left to right in the reader, opened folded or not, and a note made from a link to nothing there starts from the template; the nearest folder wins, key by key |

What the vault's `.obsidian/` said is read from Daftar's own places first, and from `.obsidian/` only when the new place is not there; the two are never put together (`no-obsidian-folder.md`): `files.ignore`, `[daily]`, `templates.folder`, `[properties.types]`, `[tasks.statuses.<id>]` and `home.*` in `.daftar.toml`, and `.daftar/icons.json`, `.daftar/quotes.json` and `.daftar/bookmarks.json`. Nothing else in `.daftar/` reaches the phone.

The settings only this app has live in `[android]`:

| Key | Value | Setting |
| --- | --- | --- |
| `android.appearance.text_scale` | 85 to 150 | the text size, in percent |
| `android.appearance.line_width` | `narrow`, `comfortable`, `full` | the line width |
| `android.appearance.line_spacing` | 100 to 160 | the line spacing, in percent |
| `android.appearance.persian_font` | a boolean | Persian letters set in Vazirmatn |
| `android.appearance.start_screen` | `home`, `browse`, `tasks`, `search` | where the app opens |
| `android.appearance.stylus_spotlight` | a boolean | the mark under a hovering pen |
| `android.appearance.hide_completed_tasks` | a boolean | finished tasks left out of a note |
| `android.appearance.hold_to_define` | a boolean | a hold on a word opens the dictionary |
| `android.appearance.dynamic_color` | a boolean | the app's chrome in the wallpaper's colours (Material You), from Android 12; the notes keep naz's accents |
| `android.appearance.keep_screen_on` | a boolean | the screen held awake in a note |
| `android.appearance.tap_full_screen` | a boolean | a tap hides the bars on a wide window |
| `android.appearance.widget_opacity` | 0 to 100 | the widgets' background |
| `android.files.sort` | `name`, `recently_opened`, `recently_changed` | the browser's order |
| `android.git.sync_interval` | 0 to 24 | the background refresh, in hours; 0 is off |
| `android.git.wifi_only` | a boolean | background sync on Wi-Fi only |
| `android.git.ssh_port_443` | a boolean | SSH over port 443 |
| `android.git.image_policy` | `on_demand`, `prefetch_on_wifi`, `never` | when pictures are fetched |
| `android.calendar.work_start`, `android.calendar.work_end` | an hour | the working day of the week notes |

Kept on the phone and never written to a vault: the access token and the SSH keys, the app lock, the repositories and how each is fetched, which vault is being read, the scratchpad's and the week notes' vault, the phone's calendars, the author and the verifier, a home picture chosen from the gallery, the folded rail, and whether the vault's settings are followed.

`[agents] read_only_clones = false` is read too. Nothing in this app sends a note to a model; a feature that would has to ask it first.

### Open Knowledge Format

The [Open Knowledge Format](https://github.com/open-knowledge-format/open-knowledge-format) is knowledge as Markdown files with front matter that says where a text came from, who confirmed it and when it goes stale. The app reads it in any note, as [the spec](https://github.com/elcuaderno/daftar-linux/blob/main/docs/specs/open-knowledge-format.md) shared with Daftar for Linux and the Mac says; a note with no `type` is read as before.

- **A concept** is a note whose front matter has a `type`. Its Properties sheet opens with a Concept row: the type, the trust tier (Unverified, Machine-confirmed, Human-reviewed), the status when it is not stable, and "Stale since" when `stale_after` has passed.
- **The reader** says one line above a deprecated or stale concept, with a link to what replaced it when `superseded_by` names a note.
- **Quick open and search** show a deprecated concept dimmed, and quick open lists it after the others of its rank.
- **Mark as Verified**, in the Concept row, adds one `{ by, at }` to `verified` and leaves every other line as it was. The actor is the Verifier under **Settings › Concepts**, else the part of the author's email before the `@`.
- **Markdown links** resolve as OKF says: `/path` from the bundle's root (the nearest folder whose `index.md` has `okf_version`, else the vault's root), any other path from the note's folder. A resolved one is a link like a wikilink, in backlinks and the graph.

The audit, the MCP server and the bundle export are `daftar-cli`'s, which does not run on Android.

## Writing

The editor writes a whole note, and the quick writes change one line: tick an open task, add a task under a project heading, move a task to another day, and append a captured line to a scratchpad. Each is a commit of its own, and each reads the file again before it writes, so a change that came from another device in the meantime is never written over.

**Nothing is offered unless the host says it can be done.** A read-only deploy key and a `Contents: read-only` token both behave exactly like working credentials until the moment of the push. So the app asks outright — `permissions.push` on the REST transport, an SSH push opened and abandoned at the advertisement on the other — records the answer per vault, and hides every write affordance where the answer is no. It also asks for a name and an email to commit as: a commit attributed to the app rather than to the person who made it is worse than no commit.

**A repeating task comes back.** Ticking one writes two lines: the next occurrence, then the one just finished. Every date on the line moves by the same number of days — the rule decides how far the leading date travels, due before scheduled before start, and the rest follow — so a task scheduled three days before it is due stays that way. A repeat left for weeks comes back in the future rather than immediately overdue again. Only the plain intervals are acted on (`every day`, `every 2 weeks`, `every month`, `every year`, with or without `when done`), and months and years of the Jalali calendar (`every jalali month`, `every 3 jalali months`, `every jalali year`), which keep a task on the same day of the Jalali month while its dates stay Gregorian, as [the shared spec](https://github.com/elcuaderno/daftar-linux/blob/main/docs/specs/jalali-recurrence.md) sets out; a rule needing a weekday or an ordinal, or a number over 10,000, is not guessed at, because guessing at a repeat rule writes a wrong date into a file somebody relies on: the task is ticked with no next occurrence, as it is with no date to move, and Obsidian or the desk writes the next one. Such a task's planned days (scheduled, due and start) are shown as Jalali days, `۱۲ دی ۱۴۰۵`, in the task lists, on the board and in the reader, while the line keeps its Gregorian dates ([the spec](https://github.com/elcuaderno/daftar-linux/blob/main/docs/specs/jalali-dates-on-tasks.md)).

**A task can be pushed back.** Holding a task — in the task list, or its box in a note — offers tomorrow, the weekend, next Monday or a date. The date the task is filed under — due, else scheduled — goes to the chosen day, so the task always leaves the group it was in; its other dates (due, scheduled, start) move by the same number of days, as a repeat's do, so a task scheduled three days before it is due stays that way. With neither date on the line, a scheduled date is added. Created and done dates, a repeat rule and a block id stay where they are. The move can be undone from the snackbar: the line goes back to the bytes it was, while it is still the line the move wrote.

**An edit is never a patch.** It is stored as an intent — the line to find, the line to write — and re-applied to whatever the file says at the moment it reaches the repository. An edit queued on a train lands in the current file rather than reverting a morning's work at the desk, and a task already ticked at the desk is a quiet no-op rather than a conflict. GitHub's own blob-sha check refuses a stale write, and the answer to that refusal is to read again and re-apply, never to force it through.

**An edit made with no signal is kept.** It is applied on the device straight away, so the app tells the truth about what it was asked to do, and queued. The queue is flushed at the *start* of the next sync, before anything is pulled down — a pull that overwrote a queued edit's file would be indistinguishable from losing it.

**A new note starts from a template, and never replaces one.** The browser offers it where the vault can be written and has a templates folder. The note goes in the folder being browsed, named by its title, with the template's variables filled the way Obsidian fills them. If a note of that name is already there — or arrives from the desk while the new one waits in the queue — the edit is refused rather than written over it.

Capture is reachable from the share sheet, the text-selection menu, a launcher shortcut and a button on the tasks widget, because the point of it is the thought that arrives away from the desk. Sharing to **Shopping List** instead puts the text on the shopping list, one item a line; it is in the share sheet only while the vault being read names its note with `shopping.note` and can be written.

### Icons

If the vault uses Obsidian's [Iconic](https://github.com/gfxholo/iconic) plugin, the browser, search results and a note's own header show the icons it assigns, in the colours it assigns them.

The assignments are read from the vault itself, at `.obsidian/plugins/iconic/data.json` — the one file under a dot-directory that syncs, because it is part of how the vault reads rather than editor configuration. Changing an icon in Obsidian and committing is all it takes; nothing is compiled in.

Glyphs come from [Lucide](https://lucide.dev), flattened into a single asset by `tools/lucide.py` rather than shipped as 2,112 drawables. Emoji assignments render as themselves. An icon the set does not have falls back to the default rather than leaving a gap.

## Milestones

- [x] **M1** — sync: token storage, GitHub client, incremental planner, resumable first sync
- [x] **M2** — reader: markdown rendering, folder browser, note screen
- [x] **M3** — vault: wikilinks, embeds, callouts, backlinks, outline
- [x] **M4** — search: full-text index with ranking and excerpts
- [x] **M5** — hard content: images, diagrams, maths, right-to-left
- [x] **M6** — release: background sync, settings, permissions
- [x] **M7** — git-over-SSH as an alternative transport
- [x] **M8** — the vault's own icons, from the Iconic plugin
- [x] **M9** — background sync that actually runs, and releases signed from a tag
- [x] **M10** — attachments: PDFs read in place, everything else handed off
- [x] **M11** — tasks across the whole vault, with a daily summary
- [x] **M12** — several vaults, each separate
- [x] **M13** — unlinked mentions, widgets, an SSH panel that tests a key
- [x] **M14** — syntax colouring for the languages the tokeniser has no grammar for
- [x] **M15** — settings that are about reading, find in note, and a one-hop graph
- [x] **M16** — tabs, with per-tab history, restored where you left them
- [x] **M17** — the small amount of writing, gated on what the credential may actually do
- [x] **M18** — a files drawer, so another note is reachable without leaving this one

Not done: an onboarding flow (setup lives in Settings instead), and a general editor, which remains out of scope — see [Writing](#writing) for what is in it.

## Releasing

Releases are cut from a tag and built by CI. Nothing is published by hand.

```bash
just bump 0.2.0                 # versionName, versionCode, changelog stub
$EDITOR fastlane/metadata/android/en-US/changelogs/200.txt
git commit -am "chore: release 0.2.0"
git tag -a v0.2.0 -m 'v0.2.0' && git push --follow-tags
```

The tag must be **annotated**: `git push --follow-tags` ignores a lightweight one, so the commit lands, the workflow never fires, and the release is silently missing.

`versionCode` is derived from the version — `0.2.0` is `200`, `1.12.3` is `11203` — so it can never go backwards. Both are literals in `app/build.gradle.kts` rather than computed, because F-Droid reads them out of that file to decide an update exists. The workflow refuses a tag that disagrees with what the file says.

### Signing

An app's identity is its signing key. Sign with an unrelated key and the only way to update an installed copy is to uninstall it, which takes the synced vault, the access token and the on-device SSH key with it. So the key is generated once and kept:

```bash
keytool -genkeypair -v -keystore daftar-release.jks \
    -alias daftar -keyalg RSA -keysize 4096 -validity 10000
```

Keep the `.jks` and its passwords somewhere they survive losing the machine. Locally, point the build at them with a `keystore.properties` at the repository root — gitignored, alongside `*.jks`:

```properties
storeFile=/absolute/path/to/daftar-release.jks
storePassword=…
keyAlias=daftar
keyPassword=…
```

In CI Gradle builds the files unsigned, and a job of its own, which runs no code of the build, signs them with `apksigner` and `jarsigner`. The same four values come to it from the repository secrets `KEYSTORE_BASE64` (`base64 -w0 daftar-release.jks`), `KEYSTORE_PASSWORD`, `KEY_ALIAS` and `KEY_PASSWORD`. That job refuses to run without `KEYSTORE_BASE64`. **On your own machine, with no `keystore.properties`, the release build falls back to the debug key**, which is what keeps this repository buildable by anyone who clones it.

**The key changed after 0.87.0**, because the first one leaked in December 2026. `signing/daftar.lineage` is a statement, signed by the first key, that names the new key as its successor. Each release carries it, so an update over an older release keeps the app's data, and after that update Android refuses an APK signed only with the first key. Update to a newer release, and do not install an APK that anyone sends you. The file is public; the sign job reads it from the tagged commit, signs with scheme v3 alone and refuses to publish another certificate.

| Releases | Certificate SHA-256 |
| --- | --- |
| up to 0.87.0 | `84d957e4637c765d7d4245fe2009d21234c74cced46befab737e074aba1bed1c` (leaked) |
| after 0.87.0 | `238177be9aea3f7f83dc820aabbfe16c5c24b2fcfaf933169d6e673dafeb5ccd` |

Every release carries its certificate's SHA-256 fingerprint in the notes. Check it against the table before installing an update:

```bash
apksigner verify --print-certs daftar-0.2.0.apk
```

A release after 0.78.0 also carries an attestation: `gh attestation verify daftar-X.Y.Z.apk -R elcuaderno/daftar-android` says that this repository's workflow made the file, and from which commit.

### F-Droid

`fdroid/me.parham1995.notes.yml` is the metadata to submit as a merge request against [fdroiddata](https://gitlab.com/fdroid/fdroiddata). The description, changelogs and screenshots are not in it — F-Droid reads those from `fastlane/metadata/` in this repository, so there is only one copy of that text.

Two things to know before submitting:

- The app is declared `NonFreeNet`. It reads the vault from GitHub and cannot be used without an account there. That is accurate, and declaring it is better than a reviewer finding it.
- **`mermaid.min.js` is the likely sticking point.** F-Droid's scanner flags it as a binary in the source tree, correctly — minified output is not the preferred form for modification. It is the unmodified MIT-licensed npm dist, and the metadata carries a `scanignore` for it, but expect pushback. The ways out, in increasing order of effort: argue the exception, build Mermaid from source in a `prebuild` step, or ship diagrams as plain code blocks in the F-Droid build.

F-Droid builds from source and, when its build matches, ships the APK of the GitHub release with this app's own signature (`Binaries` and `AllowedAPKSigningKeys` in the metadata), so an F-Droid install and a GitHub-release install can update each other.

### Google Play

Each release also carries `daftar-X.Y.Z.aab`, the same build as an Android App Bundle, which is what Google Play takes. The workflow refuses a bundle whose certificate differs from the APK's; for Google Play that certificate is only the upload key. Since 29 December 2026 Google makes and holds the key that signs the Play copies (certificate SHA-256 `fd8b8e05d212811ca78e12bb0d64d6ad2fd884085639ad817e0e259fa5bcdf23`), so a leak of this app's own key cannot reach them.

**A copy from Google Play and a copy from GitHub, Obtainium or F-Droid cannot update each other.** Stay with the source you installed from. To change it, sync first, then uninstall the app, which deletes the vault's copy on the phone, the token and the on-device SSH key.

The listing's texts are the same `fastlane/metadata/android/en-US/` that F-Droid reads (title at most 30 characters, short description at most 80).

## Setting up over adb

With the phone connected, `tools/daftar` drives the installed app from a terminal: `tools/daftar add-vault OWNER REPO`, `tools/daftar transport REPO ssh`, `tools/daftar key REPO` to print the public key to register as a deploy key, `tools/daftar test-key REPO`, `tools/daftar sync`, `tools/daftar status`. Only the adb shell can reach the receiver behind it.

## Testing

```bash
just test    # JVM unit tests: parser, link resolver, sync planner, transport
just lint    # ktlint + Android lint (warnings are errors)
just ci      # everything CI runs
```

There are no instrumentation tests and CI runs no emulator. The markdown and sync modules are pure JVM by construction, which is the point of keeping them free of Android — their tests run in seconds. Compose is covered too, under Robolectric: not how it looks, but whether a tap reaches a handler and whether two things drawn in the same slot land on top of each other, which is where this app's shipped bugs have actually been.

### The command table

The three Daftar apps name their commands from one table, `commands.json` beside [the redesign spec](https://github.com/elcuaderno/daftar-linux/blob/main/docs/specs/redesign.md) in daftar-linux. This app keeps a copy at `core/obsidian/src/main/resources/commands.json`: `just commands` copies it from a `daftar-linux` checkout beside this one, and `theCopyIsTheSpecs` fails when the two differ (on CI against daftar-linux's branch of the same name when it has one, else its `main`; a tag always against `main`). Every command the phone has is a `command_*` string in sentence case that a test holds to the table's title. This release ships the table's version 3.

### The shared specs

`features.json` says which of the [shared specs](https://github.com/elcuaderno/daftar-linux/blob/main/docs/specs/README.md) this app has and since which version; the table there is made from it. `just features-check` holds it to the code and the tags, and `just bump` gives what waits for a release its version; both need a `daftar-linux` checkout beside this one, or the one `DAFTAR_LINUX` names.

### The shared test cases

The rules of a task line and of a repeat are the same in the three apps, and [the shared cases](https://github.com/elcuaderno/daftar-linux/tree/main/docs/specs/cases) hold them. This app keeps a copy in `core/markdown/src/test/resources/cases/`, which `SharedCasesTest` runs: `just cases` copies it from a `daftar-linux` checkout beside this one, and `the copy is the specs` fails when the two differ (on CI, from daftar-linux's branch of the same name or its `main`).

## Related

- [notes-cli](https://github.com/parham-alvani/notes-cli) — cleans up and optimises images in the same vault

## License

[GPL-3.0](LICENSE)

A note's title and headings are set in [Literata](https://github.com/googlefonts/literata) and Persian letters in [Vazirmatn](https://github.com/rastikerdar/vazirmatn). Both ship in the app and are licensed separately under the SIL Open Font License 1.1 — see [`licenses/Literata-OFL.txt`](licenses/Literata-OFL.txt) and [`licenses/Vazirmatn-OFL.txt`](licenses/Vazirmatn-OFL.txt).

The dictionary is [Open English WordNet](https://en-word.net) 2025, licensed under [CC BY 4.0](https://creativecommons.org/licenses/by/4.0/), reduced to headwords, definitions, examples and synonyms by `just dictionary`.
