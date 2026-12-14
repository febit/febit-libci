# Febit LibCI - Embedded GitLab CI Templates

Bundles GitLab CI templates as classpath resources for `TemplateResourceLoader`, resolving `template:` includes
without network access.

For developers consuming LibCI from Maven or Gradle.

## Resources

- Templates: `org/febit/libci/gitlab/ci/templates/**/*.gitlab-ci.yml`, fetched at the `gitlab-templates` tag in
  `gradle/libs.versions.toml`. Only `.gitlab-ci.yml` files are packaged.
- License: `META-INF/licenses/gitlab-ci-templates/LICENSE`, the upstream GitLab license.

## Use

```java
import org.febit.libci.engine.DocumentLoader;
import org.febit.libci.engine.resource.loader.TemplateResourceLoader;
import org.febit.libci.engine.resource.source.FileSystemSource;
import org.febit.libci.gitlab.EmbeddedGitlabTemplates;

import java.nio.file.Path;

var entry = FileSystemSource.create(Path.of(".")).resource(".libci.yml");
var doc = DocumentLoader.loader()
        .entry(entry)
        .resourceLoader(TemplateResourceLoader.of(new EmbeddedGitlabTemplates()))
        .load();
```

Jenkins registers this loader by default; set `features.gitlabTemplates: false` to disable it. Disabled template
includes fail with a configuration hint.
`template:` include names are unchanged, for example `Bash.gitlab-ci.yml` or `Jobs/Build.gitlab-ci.yml`.

## Build

```bash
./gradlew :libci-embedded-gitlab-templates:test
```

`build` and `test` fetch the archive and LICENSE when `fetchGitlabTemplates` is not up-to-date.
