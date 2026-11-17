// Root build: lets IntelliJ and Gradle run everything from the repo root.
// Modules are added here with include(...). The backend is one deployable (see docs/adr/0001).
rootProject.name = "pt-service-backend"

include("api")
