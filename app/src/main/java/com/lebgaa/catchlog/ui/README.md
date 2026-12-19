# UI Layer

Activities, Fragments, ViewModels, RecyclerView adapters, dialogs, and UI-state models belong here (Role B). XML resources remain under `app/src/main/res/`.

`ui/main/MainActivity.kt` currently displays only a build-verification placeholder. Feature screens must follow the navigation, accessibility, and error-state contracts in `docs/03_ARCHITECTURE.md` and must not call databases or Supabase directly.
