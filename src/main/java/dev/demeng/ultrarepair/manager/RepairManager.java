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

package dev.demeng.ultrarepair.manager;

import dev.demeng.pluginbase.Schedulers;
import dev.demeng.pluginbase.Services;
import dev.demeng.pluginbase.Sounds;
import dev.demeng.pluginbase.text.Text;
import dev.demeng.ultrarepair.UltraRepair;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Map.Entry;
import java.util.Objects;
import net.milkbowl.vault.economy.Economy;
import org.bukkit.Material;
import org.bukkit.Registry;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.Damageable;
import org.bukkit.inventory.meta.ItemMeta;

public class RepairManager {

  private static final String COOLDOWN_BYPASS_PERMISSION = "ultrarepair.bypass.cooldown";
  private static final String COST_BYPASS_PERMISSION = "ultrarepair.bypass.cost";

  private record CostException(Material material, String name, List<String> lore,
                               Integer customModelData, Map<Enchantment, Integer> enchants,
                               double cost) {

    boolean matches(ItemStack stack) {
        if (stack.getType() != material) {
          return false;
        }

        final ItemMeta meta = stack.getItemMeta();

        if (name != null) {
          if (meta == null || !meta.hasDisplayName() || !meta.getDisplayName().equals(name)) {
            return false;
          }
        }

        if (lore != null) {
          if (meta == null || !meta.hasLore() || !lore.equals(meta.getLore())) {
            return false;
          }
        }

        if (customModelData != null) {
          if (meta == null) {
            return false;
          }

          // The config has a single number, which stands for the first float.
          final List<Float> floats = meta.getCustomModelDataComponent().getFloats();
          if (floats.isEmpty() || floats.getFirst().intValue() != customModelData) {
            return false;
          }
        }

        if (enchants != null) {
          for (Entry<Enchantment, Integer> entry : enchants.entrySet()) {
            if (stack.getEnchantmentLevel(entry.getKey()) != entry.getValue()) {
              return false;
            }
          }
        }

        return true;
      }
    }

  private final UltraRepair i;
  private final Map<Player, Long> cooldowns = new HashMap<>();
  private final List<CostException> costExceptions = new ArrayList<>();

  private long handCooldown;
  private long allCooldown;
  private double defaultCost;
  private double durabilityCostMultiplier;
  private String handSound;
  private String allSound;

  public RepairManager(UltraRepair i) {
    this.i = i;
    reload();
  }

  public void reload() {

    costExceptions.clear();

    this.handCooldown = i.getSettings().getLong("cooldown.hand") * 1000L;
    this.allCooldown = i.getSettings().getLong("cooldown.all") * 1000L;
    this.defaultCost = i.getSettings().getDouble("default-cost");
    this.durabilityCostMultiplier = i.getSettings().getDouble("durability-multiplier");

    final ConfigurationSection section = Objects.requireNonNull(
        i.getSettings().getConfigurationSection("cost-exceptions"),
        "Cost exceptions section is null");

    for (String key : section.getKeys(false)) {
      try {
        costExceptions.add(parseCostException(
            Objects.requireNonNull(section.getConfigurationSection(key))));
      } catch (IllegalArgumentException ex) {
        i.getLogger().warning("Ignoring cost exception " + key + ": " + ex.getMessage());
      }
    }

    this.handSound = i.getSettings().getString("sound.hand");
    this.allSound = i.getSettings().getString("sound.all");
  }

  private static CostException parseCostException(ConfigurationSection entry) {

    final String materialName = Objects.requireNonNull(entry.getString("material"));
    final Material material = Material.matchMaterial(materialName);
    if (material == null) {
      throw new IllegalArgumentException("Invalid material: " + materialName);
    }

    String name = null;
    if (entry.contains("name")) {
      name = Text.colorize(Objects.requireNonNull(entry.getString("name")));
    }

    List<String> lore = null;
    if (entry.contains("lore")) {
      lore = new ArrayList<>();
      for (String line : entry.getStringList("lore")) {
        lore.add(Text.colorize(line));
      }
    }

    Integer customModelData = null;
    if (entry.contains("custom-model-data")) {
      customModelData = entry.getInt("custom-model-data");
    }

    Map<Enchantment, Integer> enchants = null;
    final ConfigurationSection enchantsSection = entry.getConfigurationSection("enchants");
    if (enchantsSection != null) {
      enchants = new HashMap<>();
      for (String enchantKey : enchantsSection.getKeys(false)) {
        final Enchantment enchantment = Registry.ENCHANTMENT.match(enchantKey);
        if (enchantment == null) {
          throw new IllegalArgumentException("Invalid enchantment: " + enchantKey);
        }
        enchants.put(enchantment, enchantsSection.getInt(enchantKey));
      }
    }

    return new CostException(material, name, lore, customModelData, enchants,
        entry.getDouble("cost"));
  }

  /**
   * Checks if an item can potentially be repaired if it were damaged and not excluded from repair.
   *
   * @param stack The item to check
   * @return true if the item can potentially be repaired, false otherwise
   */
  public boolean isPotentiallyRepairable(ItemStack stack) {
    return stack != null
        && !stack.getType().isAir()
        && !stack.getType().isBlock()
        && !stack.getType().isEdible()
        && stack.getType().getMaxDurability() > 0;
  }

  /**
   * Checks if an item is ready to be repaired (i.e., is valid, currently damaged, and does not have
   * an exclusion tag).
   *
   * @param stack The item to check
   * @return true if the item is valid and damaged, false otherwise
   * @see #isPotentiallyRepairable(ItemStack)
   */
  public boolean isRepairable(ItemStack stack) {
    return isPotentiallyRepairable(stack)
        && !hasExclusionTag(stack)
        && getDamage(stack) > 0;
  }

  public boolean hasExclusionTag(ItemStack stack) {
    return stack != null && stack.getType() != Material.AIR && ExclusionTag.isPresent(stack);
  }

  public ItemStack addExclusionTag(ItemStack stack) {

    if (stack == null || stack.getType() == Material.AIR || hasExclusionTag(stack)) {
      return stack;
    }

    return ExclusionTag.add(stack);
  }

  public ItemStack removeExclusionTag(ItemStack stack) {
    return hasExclusionTag(stack) ? ExclusionTag.remove(stack) : stack;
  }

  public boolean hasAnyRepairable(Player p) {

    for (ItemStack stack : getInventoryContents(p)) {
      if (isRepairable(stack)) {
        return true;
      }
    }

    return false;
  }

  public long getHandCooldown(Player p) {

    if (isBypassingCooldown(p)) {
      return 0;
    }

    return handCooldown;
  }

  public long getAllCooldown(Player p) {

    if (isBypassingCooldown(p)) {
      return 0;
    }

    return allCooldown;
  }

  public long getRemainingCooldownMs(Player p) {

    if (isBypassingCooldown(p)) {
      cooldowns.remove(p);
      return 0L;
    }

    if (!cooldowns.containsKey(p)) {
      return 0L;
    }

    final long remaining = cooldowns.get(p) - System.currentTimeMillis();

    if (remaining <= 0) {
      cooldowns.remove(p);
      return 0L;
    }

    return remaining;
  }

  public double calculateItemCost(Player p, ItemStack stack) {

    if (isBypassingCost(p)) {
      return 0;
    }

    if (!isRepairable(stack)) {
      return 0;
    }

    double cost = defaultCost;

    for (CostException exception : costExceptions) {
      if (exception.matches(stack)) {
        cost = exception.cost;
        break;
      }
    }

    return (cost + (getDamage(stack) * durabilityCostMultiplier)) * stack.getAmount();
  }

  public double calculateInventoryCost(Player p) {

    double cost = 0;

    for (ItemStack stack : getInventoryContents(p)) {
      cost += calculateItemCost(p, stack);
    }

    return cost;
  }

  // Does not check for preconditions.
  public void repairHand(Player p) {

    cooldowns.put(p, System.currentTimeMillis() + handCooldown);
    Schedulers.sync().runLater(() -> cooldowns.remove(p), handCooldown / 50L);

    final ItemStack stack = p.getInventory().getItemInMainHand();

    if (i.isEconomyEnabled()) {
      final Economy eco = Services.get(Economy.class).orElseThrow(NullPointerException::new);
      eco.withdrawPlayer(p, calculateItemCost(p, stack));
    }

    repair(stack);
    Sounds.playToPlayer(p, handSound, 1F, 1F);
  }

  // Does not check for preconditions.
  public void repairAll(Player p) {

    cooldowns.put(p, System.currentTimeMillis() + allCooldown);
    Schedulers.sync().runLater(() -> cooldowns.remove(p), allCooldown / 50L);

    if (i.isEconomyEnabled()) {
      final Economy eco = Services.get(Economy.class).orElseThrow(NullPointerException::new);
      eco.withdrawPlayer(p, calculateInventoryCost(p));
    }

    for (ItemStack stack : getInventoryContents(p)) {
      if (isRepairable(stack)) {
        repair(stack);
      }
    }

    Sounds.playToPlayer(p, allSound, 1F, 1F);
  }

  private static int getDamage(ItemStack stack) {
    return stack.getItemMeta() instanceof Damageable meta ? meta.getDamage() : 0;
  }

  private static void repair(ItemStack stack) {
    // On Spigot, setting the item meta can drop other data, such as empty attribute modifiers.
    stack.setDurability((short) 0);
  }

  public static boolean isBypassingCost(Player p) {
    return p.hasPermission(COST_BYPASS_PERMISSION);
  }

  public static boolean isBypassingCooldown(Player p) {
    return p.hasPermission(COOLDOWN_BYPASS_PERMISSION);
  }

  public static List<ItemStack> getInventoryContents(Player p) {
    final List<ItemStack> contents = new ArrayList<>();

    for (ItemStack stack : p.getInventory().getContents()) {
      if (stack != null && stack.getType() != Material.AIR) {
        contents.add(stack);
      }
    }

    return contents;
  }
}
