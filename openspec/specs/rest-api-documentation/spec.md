# rest-api-documentation Specification

## Purpose
TBD - created by archiving change migrate-ant-to-maven. Update Purpose after archive.
## Requirements
### Requirement: OpenAPI Generation via Standard Libraries
The `j-lawyer-io` REST API documentation (`swagger.json`) SHALL be generated using standard OpenAPI/Swagger annotation libraries and a Maven build plugin on every build, and SHALL be packaged into the war as a build artifact rather than committed to the repository or hand-maintained.

#### Scenario: JSON generated during Maven build
- **WHEN** the `j-lawyer-io` module is built by Maven
- **THEN** `swagger.json` is produced by the OpenAPI library/plugin and bundled into the `j-lawyer-io.war` `swagger-ui/` directory, with no dependency on `tools/jaxrs-analyzer.jar`

#### Scenario: Generation is unconditional
- **WHEN** the module is built without any special profile or flag
- **THEN** `swagger.json` is regenerated from the current annotations (there is no opt-in `swagger-regen` profile and no committed copy that can go stale)

#### Scenario: Swagger UI keeps loading the static JSON
- **WHEN** a user opens the Swagger UI at `/j-lawyer-io/swagger-ui/`
- **THEN** the UI loads the relative `swagger.json` exactly as before (no UI wiring change)

#### Scenario: Security and tags applied during finalization
- **WHEN** the generated spec is finalized for packaging
- **THEN** `SwaggerFinalizer` injects the HTTP Basic `securityDefinitions`, the global `security` requirement, and the uniform error envelope before the spec is overlaid into `swagger-ui/`

### Requirement: Swagger JSON Semantic Compatibility
The generated `swagger.json` SHALL remain semantically identical to the previous `jaxrs-analyzer` output so that all existing REST API consumers continue to work. Formatting and key/array ordering MAY differ; the API contract MUST NOT.

#### Scenario: Metadata preserved
- **WHEN** the new `swagger.json` is generated
- **THEN** it declares title `j-lawyer-io`, version `8`, basePath `/j-lawyer-io/rest`, and schemes `http,https`

#### Scenario: Security definitions preserved
- **WHEN** the new `swagger.json` is generated
- **THEN** it contains the same HTTP Basic `securityDefinitions` and the same global `security` requirement previously injected by `AddBasicAuthToJson`

#### Scenario: Tags preserved
- **WHEN** the new `swagger.json` is generated
- **THEN** it contains the same tag set and the same operation-to-tag assignments previously produced by `AddSwaggerTagsToJson`

#### Scenario: Paths and schemas preserved
- **WHEN** the new `swagger.json` is compared against the prior output
- **THEN** the set of paths, HTTP methods, parameters, request/response media types, and model definitions are equivalent, with no added, removed, or renamed entries

