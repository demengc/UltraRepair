/*
 * MIT License
 *
 * Copyright (c) 2026 Demeng Chen
 *
 * Permission is hereby granted, free of charge, to any person obtaining a copy
 * of this software and associated documentation files (the "Software"), to deal
 * in the Software without restriction, including without limitation the rights
 * to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
 * copies of the Software, and to permit persons to whom the Software is
 * furnished to do so, subject to the following conditions:
 *
 * The above copyright notice and this permission notice shall be included in all
 * copies or substantial portions of the Software.
 *
 * THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
 * IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
 * FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
 * AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
 * LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
 * OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE
 * SOFTWARE.
 */

package dev.demeng.ultrarepair.command;

import dev.demeng.pluginbase.Common;
import dev.demeng.pluginbase.lib.lamp.annotation.Command;
import dev.demeng.pluginbase.lib.lamp.annotation.Subcommand;
import dev.demeng.pluginbase.lib.lamp.bukkit.annotation.CommandPermission;
import dev.demeng.pluginbase.text.Text;
import dev.demeng.ultrarepair.UltraRepair;
import java.io.IOException;
import lombok.RequiredArgsConstructor;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

@RequiredArgsConstructor
@Command({"ultrarepair", "ur"})
public class UltraRepairCmd {

  private final UltraRepair i;

  @Subcommand("info")
  public void runBase(CommandSender sender) {
    Text.tellRaw(sender, "&r");
    Text.tellRaw(sender, "&9&lRunning UltraRepair v" + Common.getVersion() + " by Demeng.");
    Text.tellRaw(sender, "&7Link: &bhttps://spigotmc.org/resources/63035/");
    Text.tellRaw(sender, "&r");
  }

  @Subcommand("help")
  public void runHelp(CommandSender sender) {
    for (String line : i.getMessages().getStringList("help")) {
      Text.tellRaw(sender, line);
    }
  }

  @Subcommand("reload")
  @CommandPermission("ultrarepair.reload")
  public void runReload(CommandSender sender) {

    try {
      i.getSettingsFile().reload();
      i.getMessagesFile().reload();
      i.getMenusFile().reload();
    } catch (IOException | InvalidConfigurationException ex) {
      Common.error(ex, "Failed to reload files.", false, sender);
      return;
    }

    i.updateBaseSettings();
    i.getRepairManager().reload();

    Text.tell(sender, i.getMessages().getString("reloaded"));
  }

  @Subcommand("exclude")
  @CommandPermission("ultrarepair.exclude")
  public void runExclude(Player player) {

    final ItemStack hand = player.getInventory().getItemInMainHand();

    if (!i.getRepairManager().isPotentiallyRepairable(hand)) {
      Text.tell(player, i.getMessages().getString("exclude-invalid"));
      return;
    }

    if (i.getRepairManager().hasExclusionTag(hand)) {
      Text.tell(player, i.getMessages().getString("exclude-already-excluded"));
      return;
    }

    player.getInventory().setItemInMainHand(i.getRepairManager().addExclusionTag(hand));
    Text.tell(player, i.getMessages().getString("exclude-success"));
  }

  @Subcommand("unexclude")
  @CommandPermission("ultrarepair.exclude")
  public void runUnexclude(Player player) {

    final ItemStack hand = player.getInventory().getItemInMainHand();

    if (!i.getRepairManager().isPotentiallyRepairable(hand)) {
      Text.tell(player, i.getMessages().getString("unexclude-invalid"));
      return;
    }

    if (!i.getRepairManager().hasExclusionTag(hand)) {
      Text.tell(player, i.getMessages().getString("unexclude-not-excluded"));
      return;
    }

    player.getInventory().setItemInMainHand(i.getRepairManager().removeExclusionTag(hand));
    Text.tell(player, i.getMessages().getString("unexclude-success"));
  }
}
