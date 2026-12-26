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

import dev.demeng.pluginbase.data.DataKey;
import dev.demeng.pluginbase.item.ItemBuilder;
import java.util.ArrayDeque;
import java.util.Deque;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;

/**
 * Marks items as excluded from repair.
 *
 * <p>Exclusions are stored in the item's persistent data container. UltraRepair 4.4.3 and older
 * wrote a raw tag at the root of the item's custom data instead, which is still recognized.
 */
final class ExclusionTag {

  private static final DataKey<Byte> KEY = DataKey.of("exclude", PersistentDataType.BYTE);

  private static final String RAW_TAG = "ultrarepair:exclude";
  private static final String CUSTOM_DATA = "minecraft:custom_data";

  private ExclusionTag() {
  }

  static boolean isPresent(ItemStack stack) {
    final ItemMeta meta = stack.getItemMeta();
    final Byte value = KEY.get(meta);
    return value != null ? value != 0 : hasRawTag(meta.getAsString());
  }

  /**
   * Returns a copy of the item with the exclusion added.
   */
  static ItemStack add(ItemStack original) {
    return ItemBuilder.create(original).data(KEY, (byte) 1).get();
  }

  /**
   * Returns a copy of the item with the exclusion removed.
   */
  static ItemStack remove(ItemStack original) {

    final ItemStack stack = original.clone();

    if (hasRawTag(stack.getItemMeta().getAsString())) {
      // Deleting the raw tag requires server internals, so override it instead.
      KEY.set(stack, (byte) 0);
    } else {
      KEY.remove(stack);
    }

    return stack;
  }

  /**
   * Checks for the raw tag directly inside the custom data component. Tracks the nesting of the
   * SNBT so that matching text in names, lore, or other plugins' data is ignored.
   */
  static boolean hasRawTag(String components) {

    if (!components.contains(RAW_TAG)) {
      return false;
    }

    final Deque<String> path = new ArrayDeque<>();
    final StringBuilder token = new StringBuilder();
    char quote = 0;

    for (int i = 0; i < components.length(); i++) {
      final char c = components.charAt(i);

      if (quote != 0) {
        if (c == '\\') {
          token.append(components.charAt(++i));
        } else if (c == quote) {
          quote = 0;
        } else {
          token.append(c);
        }
        continue;
      }

      switch (c) {
        case '"', '\'' -> quote = c;
        case '{', '[' -> {
          path.push("");
          token.setLength(0);
        }
        case '}', ']' -> {
          path.pop();
          token.setLength(0);
        }
        case ',' -> token.setLength(0);
        case ':' -> {
          path.pop();
          path.push(token.toString());
          token.setLength(0);

          if (path.size() == 2
              && path.getLast().equals(CUSTOM_DATA)
              && path.getFirst().equals(RAW_TAG)) {
            return true;
          }
        }
        default -> {
          if (!Character.isWhitespace(c)) {
            token.append(c);
          }
        }
      }
    }

    return false;
  }
}
