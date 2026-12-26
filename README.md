# UltraRepair

UltraRepair lets players repair the item in their hand or their whole inventory, with configurable
costs, cooldowns, and sounds. Costs can differ per item, and items can be excluded from repair.

Downloads, setup, commands, permissions, and configuration are covered on the [SpigotMC
page](https://www.spigotmc.org/resources/63035/).

## Requirements

- Spigot or Paper for the latest Minecraft version. Older versions are not supported.
- Java 25
- [Vault](https://www.spigotmc.org/resources/34315/) and an economy plugin (optional; repairs are
  free without them)

## Development

Building needs Maven and JDK 25. Newer JDKs don't work with the Lombok version in `pom.xml`. If you
use [mise](https://mise.jdx.dev/), `mise install` installs the right JDK.

```bash
git clone https://github.com/demengc/UltraRepair.git
cd UltraRepair
mvn package
```

The plugin is `target/UltraRepair-<version>.jar`. The `original-` JAR next to it lacks the bundled
libraries and won't run on a server.

Commands, menus, configuration files, and most utilities come from
[PluginBase](https://demeng.gitbook.io/pluginbase). The code is in
`src/main/java/dev/demeng/ultrarepair`:

| Path | Contents |
|---|---|
| `UltraRepair.java` | Startup, configuration files, and the Vault check |
| `command` | The `/repair` and `/ultrarepair` commands |
| `manager` | Repairs, costs, cooldowns, and item exclusions |
| `menu` | The confirmation menu |

When you change something, keep existing servers working:

- **Excluded items:** items that players already own must stay excluded. `ExclusionTag` also reads
  the tag written by UltraRepair 4.4.3 and older.
- **Configuration files:** servers keep their old files after an update. If a change makes old files
  unusable, raise `config-version` in the file and its constant in `UltraRepair.java`. The plugin
  then refuses to load older files.
- **Minecraft updates:** update `spigot-api` in `pom.xml` and `api-version` in `plugin.yml`, then
  test on both Spigot and Paper.

## Contributing

Bug reports and pull requests are welcome. For larger changes, open an issue first. You can also ask
questions on [Discord](https://demeng.dev/discord).

## License

[MIT](LICENSE.txt)
