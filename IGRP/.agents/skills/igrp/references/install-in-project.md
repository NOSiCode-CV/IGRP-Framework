# How this skill reaches a project

The skill is shipped inside the `cv.igrp:igrp-core` jar (Nexus and Maven Central), under `META-INF/igrp/skills/igrp/`. Agents read skills from the project folder:

| Agent | Folder |
|---|---|
| Claude Code | `.claude/skills/igrp/` |
| Codex | `.agents/skills/igrp/` (`agents/openai.yaml` is Codex metadata; Claude ignores it) |

A project copies the skill into both folders with `maven-dependency-plugin`. Add once to the project's `pom.xml`, inside `<build><plugins>`:

```xml
<plugin>
  <groupId>org.apache.maven.plugins</groupId>
  <artifactId>maven-dependency-plugin</artifactId>
  <version>3.8.1</version>
  <executions>
    <execution>
      <id>igrp-skill-claude</id>
      <phase>initialize</phase>
      <goals><goal>unpack-dependencies</goal></goals>
      <configuration>
        <includeGroupIds>cv.igrp</includeGroupIds>
        <includeArtifactIds>igrp-core</includeArtifactIds>
        <includes>META-INF/igrp/skills/**</includes>
        <outputDirectory>${project.basedir}/.claude/skills</outputDirectory>
        <fileMappers>
          <fileMapper implementation="org.codehaus.plexus.components.io.filemappers.RegExpFileMapper">
            <pattern>^META-INF/igrp/skills/</pattern>
            <replacement>./</replacement>
          </fileMapper>
        </fileMappers>
        <overWriteReleases>true</overWriteReleases>
        <markersDirectory>${project.build.directory}/igrp-skill-markers/claude</markersDirectory>
      </configuration>
    </execution>
    <execution>
      <id>igrp-skill-codex</id>
      <phase>initialize</phase>
      <goals><goal>unpack-dependencies</goal></goals>
      <configuration>
        <includeGroupIds>cv.igrp</includeGroupIds>
        <includeArtifactIds>igrp-core</includeArtifactIds>
        <includes>META-INF/igrp/skills/**</includes>
        <outputDirectory>${project.basedir}/.agents/skills</outputDirectory>
        <fileMappers>
          <fileMapper implementation="org.codehaus.plexus.components.io.filemappers.RegExpFileMapper">
            <pattern>^META-INF/igrp/skills/</pattern>
            <replacement>./</replacement>
          </fileMapper>
        </fileMappers>
        <overWriteReleases>true</overWriteReleases>
        <markersDirectory>${project.build.directory}/igrp-skill-markers/codex</markersDirectory>
      </configuration>
    </execution>
  </executions>
</plugin>
```

- Any build (`mvn compile`, `mvn package`, IDE import) writes both folders. They are copied again when the `igrp-core` version changes, so do not edit these files; put project notes in the project's `CLAUDE.md` / `AGENTS.md`.
- Using only one agent: keep only its `<execution>`.
- `igrp-core` must be a dependency of the project (any scope). The project's Java version does not matter: the plugin only copies files.
- Commit the copied folders so the skill is there before the first build, or add them to `.gitignore` to always take them from the jar.
- Without Maven: open `igrp-core-<version>.jar` (a zip) and copy `META-INF/igrp/skills/igrp` to `<project>/.claude/skills/igrp` and/or `<project>/.agents/skills/igrp`.

In the framework repository itself the source is `IGRP/.agents/skills/igrp/`; the `igrp-maven-deploy` build copies it into the jar.
