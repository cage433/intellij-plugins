# intellij-plugins

Personal IntelliJ plugins.

## alex-mcguire-plugin

One plugin, so there is only ever one thing to install. Everything below lives in it.

### Find Instance Creations

Two actions, both finding usages of the Scala class under the caret restricted to instance
creation, and differing only in scope:

| Action | Id | Scope |
| --- | --- | --- |
| Find Instance Creations | `FindInstanceCreations` | whole project, tests included |
| Find Instance Creations in Production | `FindProductionInstanceCreations` | production sources only |

It exists because the equivalent built-in route cannot be automated. The Scala plugin's Find Usages
settings dialog has an "Instance creation only" checkbox, but `ScalaTypeDefinitionUsagesDialog`
clears it on every open, deliberately:

```scala
//this mode should be available only from dialog, so unselect it every time
myCbOnlyNewInstances.setSelected(false)
```

So the box has to be ticked by hand on every search, and no persisted setting can change that.

### What it searches

The action collects the search elements itself: the class's constructors plus every `apply` in its
companion whose return type is the class. Matches:

- `new Foo(...)` - all constructors.
- `Foo(...)` on a case class, via the synthetic `apply`.
- `Foo(...)` where the companion has a hand-written `apply` returning `Foo`.

That last case is deliberately wider than the Scala plugin's own "Instance creation only", whose
`applyFactoryMethods` keeps only *synthetic* applies. In a codebase that rarely writes `new`, the
built-in filter misses most instantiations.

Both set the scope on their own options object - `GlobalSearchScope.projectScope` and
`GlobalSearchScopesCore.projectProductionScope` - so the IDE-wide default Find Usages scope is left
alone. Neither searches libraries; `GlobalSearchScope.allScope` would widen the unrestricted one if
that is ever wanted.

Both rows stay in the menu at all times and grey out when the caret is not on a Scala class, rather
than disappearing.

### Binding it

```vim
nmap <leader>N <Action>(FindInstanceCreations)
nmap <leader>P <Action>(FindProductionInstanceCreations)
```

### Window title

The platform titles a window `topaz [~/tz/topaz-01/topaz] - RiskPriceCalcs.scala [topaz.valuation.main]`.
With a dozen sbt worktrees open, all of them projects named `topaz` under `~/tz/topaz-NN/topaz`, the
one part that identifies the window is buried in the middle. This replaces the title with
`topaz-01` and nothing else.

Both halves come from `FrameTitleBuilder`, an application service, so the whole format is replaced
by overriding it:

- the file half returns the empty string, and `ProjectFrameHelper` drops blank parts rather than
  leaving a dangling separator;
- the project half walks up the project's path and returns the first directory name that no other
  open project shares. `~/tz/topaz-01/topaz` beside its siblings gives `topaz-01`; a project whose
  own directory name is already unique, like `~/repos/intellij-plugins`, gives `intellij-plugins`.

So the name only lengthens when it has to: with a single topaz worktree open the title reads
`topaz`, and it becomes `topaz-01` once a second one is opened.

A window only works its title out when it has reason to redraw it, so the windows already open when
the set of projects changes would otherwise keep a title computed against the old set - the first
worktree stays `topaz` while its siblings arrive. `RetitleOtherWindows` retitles them, hooked to
project open as a `postStartupActivity` and to project close as a `ProjectCloseListener`. It sets
the frame title directly, which is public API but skips any `titleInfoProvider` suffix; none of the
bundled providers are active in a normal run, and the next title update the platform does for itself
would put such a suffix back.

`FrameTitleBuilder` is `@ApiStatus.Experimental`, and an override that stops compiling or stops
being picked up is the kind of thing to check after an IDE upgrade. The failure is cosmetic: the
platform's own title comes back.

### Project tab order

The macOS project tabs are kept in a fixed order: everything that is not a
topaz worktree first and alphabetical, then `topaz-main`, then the development worktrees
`topaz-01 .. topaz-NN` numerically, then the PR review worktrees `topaz-pr-NN`. A worktree is named
by the directory above the project, since they are all projects called `topaz` at
`~/tz/topaz-NN/topaz`.

What the eye sees is IntelliJ's own tab bar - with the New UI on macOS, `MacWinTabsHandlerV2` draws
a `WindowTabsComponent`, a `JBTabs` whose `TabInfo.getObject()` is the frame - so sorting it is
`sortTabs(Comparator<TabInfo>)`, public API.

Underneath, the windows are also a native macOS tab group made by `JdkEx.setTabbingMode`, and that
is the order macOS's own Show Next Tab walks, so sorting only the visible bar leaves tab switching
going its own way. The native half copies `WindowTabsComponent.moveTabToNewIndex`, which is what
dragging a tab runs: on the AppKit main thread, take the window out of its `NSWindowTabGroup` with
`removeWindow:` and put it back with `insertWindow:atIndex:`.

Doing that any other way is not a detail. Calling `addTabbedWindow:ordered:` on the EDT for a window
already in the group does not move it - AppKit goes through
`-[NSWindowStackController insertWindow:atIndex:]` into full screen handling and SIGTRAPs the IDE.

`WindowTabsComponent` keeps a private frame-to-index map used when tabs are later inserted or
removed; `recalculateIndexes` refreshes it and is called reflectively. A failure there is worth a
misplaced tab, nothing more, so it is swallowed.

`SortTabsOnProjectChange` re-imposes the order whenever a project opens or closes, since a new
project's tab is added at the end and a closing one leaves a gap. The action `SortProjectTabs` does
the same on demand, which is what puts things back after dragging a tab about.

None of the above is public, supported API, so it is worth a look after an IDE upgrade. A change in
`WindowTabsComponent` would most likely leave the tabs unsorted; a change in the native sequence is
the one that could crash the IDE, as it already did once.

### Close Others and Pin

Id `CloseOthersAndPin`, for switching focus to a new piece of work:
closes every open editor tab except the focused one - pinned tabs included, and across every split -
then pins the survivor.

The built-in `CloseAllEditorsButActive` leaves pinned tabs open and does not pin anything, which is
why this exists. Pinned files are unpinned first, since the pin is what protects a tab from being
closed.

It appears in `CloseEditorsGroup`, so it shows up both on the editor tab right-click menu and under
Window -> Editor Tabs.

```vim
nmap <leader>o <Action>(CloseOthersAndPin)
```

That would replace the current `<leader>o` mapping to `CloseAllEditorsButActive`.

### Building

Gradle 9.7.1 via the checked-in wrapper, toolchain Java 25 - IntelliJ 2026.2 ships class files at
major version 69, so anything earlier cannot compile against it.

```
./gradlew :alex-mcguire-plugin:runIde       # try it in a sandbox IDE
./gradlew :alex-mcguire-plugin:buildPlugin  # zip in build/distributions, install from disk
```

From 2026.3 each IDE wants to know where every installed plugin updates from, and warns about a
plugin installed from disk that it cannot place. So `buildPlugin` also writes `updatePlugins.xml` at
the repo root, a custom plugin repository listing the zip it just built. It is not committed, as it
holds this machine's absolute path. Each IDE has `file:///Users/alex/repos/intellij-plugins/updatePlugins.xml`
under Settings -> Plugins -> gear -> Manage Plugin Repositories, and "Initialize Missing Plugin
Update Sources" (Find Action) attaches the installed plugin to it. Bumping `version` and rebuilding
then shows up as an ordinary plugin update.

### Version pins to review on an IDE upgrade

`alex-mcguire-plugin/build.gradle.kts` pins `intellijIdeaUltimate("262.10315.125")` and
`plugin("org.intellij.scala", "2026.2.19")`. Pin the IDE by **build number**, not by `"2026.2"`: that
resolves to the initial 2026.2 release, IU-262.8665.258, while Scala 2026.2.19 declares
`since-build="262.10315"` and is refused as incompatible in the sandbox. The two pins have to move
together. `local("/Applications/IntelliJ IDEA.app")` in place of `intellijIdeaUltimate(...)` is the
no-download alternative, at the cost of a machine-specific path.

`ScalaFindUsagesConfiguration`, `ScalaTypeDefinitionFindUsagesOptions` and the flag read inside
`getPrimaryElements()` are Scala plugin internals with no compatibility promise. A break shows up as
the action finding nothing rather than as an error, so it is worth a quick check after each upgrade.
