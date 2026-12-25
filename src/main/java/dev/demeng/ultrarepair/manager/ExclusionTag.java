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

import java.lang.reflect.Field;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Map;
import org.bukkit.Bukkit;
import org.bukkit.NamespacedKey;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;

/**
 * Marks items as excluded from repair.
 *
 * <p>Exclusions are stored in the item's persistent data container where available, and as a raw
 * root NBT tag on older servers. Raw tags are recognized on every version, since UltraRepair 4.4.3
 * and older used them everywhere and such items can outlive server upgrades.
 */
final class ExclusionTag {

  private static final String RAW_TAG = "ultrarepair:exclude";
  private static final String CUSTOM_DATA = "minecraft:custom_data";

  private static final boolean HAS_PERSISTENT_DATA = metaHasMethod("getPersistentDataContainer");
  // Added alongside item components, which replaced root NBT tags in 1.20.5.
  private static final boolean HAS_COMPONENTS = metaHasMethod("getAsComponentString");

  private ExclusionTag() {
  }

  static boolean isPresent(ItemStack stack) {

    final ItemMeta meta = stack.getItemMeta();

    if (meta == null) {
      return false;
    }

    if (HAS_PERSISTENT_DATA) {
      final Byte value = PersistentTag.get(meta);
      if (value != null) {
        return value != 0;
      }
    }

    return hasRawTag(meta);
  }

  /**
   * Returns a copy of the item with the exclusion added.
   */
  static ItemStack add(ItemStack original) {

    final ItemStack stack = original.clone();
    final ItemMeta meta = stack.getItemMeta();

    if (HAS_PERSISTENT_DATA) {
      PersistentTag.set(meta, (byte) 1);
    } else {
      getLegacyTags(meta).put(RAW_TAG, createLegacyByteTag());
    }

    stack.setItemMeta(meta);
    return stack;
  }

  /**
   * Returns a copy of the item with the exclusion removed.
   */
  static ItemStack remove(ItemStack original) {

    final ItemStack stack = original.clone();
    final ItemMeta meta = stack.getItemMeta();

    if (!HAS_PERSISTENT_DATA) {
      getLegacyTags(meta).remove(RAW_TAG);
    } else if (hasRawTag(meta)) {
      // Deleting raw tags requires server internals on modern versions, so override them instead.
      PersistentTag.set(meta, (byte) 0);
    } else {
      PersistentTag.remove(meta);
    }

    stack.setItemMeta(meta);
    return stack;
  }

  private static boolean hasRawTag(ItemMeta meta) {
    return HAS_COMPONENTS
        ? hasRawTag(meta.getAsString())
        : getLegacyTags(meta).containsKey(RAW_TAG);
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

  // Before components, CraftMetaItem kept every root tag it did not recognize in this map.
  @SuppressWarnings("unchecked")
  private static Map<String, Object> getLegacyTags(ItemMeta meta) {

    for (Class<?> c = meta.getClass(); c != null; c = c.getSuperclass()) {
      try {
        final Field field = c.getDeclaredField("unhandledTags");
        field.setAccessible(true);
        return (Map<String, Object>) field.get(meta);
      } catch (NoSuchFieldException ignored) {
        // Declared by a superclass.
      } catch (IllegalAccessException ex) {
        throw new IllegalStateException("Failed to access item tags", ex);
      }
    }

    throw new IllegalStateException("Unsupported item meta: " + meta.getClass().getName());
  }

  private static Object createLegacyByteTag() {

    final String nmsPackage = Bukkit.getServer().getClass().getPackage().getName()
        .replace("org.bukkit.craftbukkit", "net.minecraft.server");

    try {
      return Class.forName(nmsPackage + ".NBTTagByte").getConstructor(byte.class)
          .newInstance((byte) 1);
    } catch (ReflectiveOperationException ex) {
      throw new IllegalStateException("Failed to create item tag", ex);
    }
  }

  private static boolean metaHasMethod(String name) {
    try {
      ItemMeta.class.getMethod(name);
      return true;
    } catch (NoSuchMethodException ex) {
      return false;
    }
  }

  // Separate class so that servers without persistent data never load these types.
  private static final class PersistentTag {

    private static final NamespacedKey KEY = new NamespacedKey("ultrarepair", "exclude");

    static Byte get(ItemMeta meta) {
      return meta.getPersistentDataContainer().get(KEY, PersistentDataType.BYTE);
    }

    static void set(ItemMeta meta, byte value) {
      meta.getPersistentDataContainer().set(KEY, PersistentDataType.BYTE, value);
    }

    static void remove(ItemMeta meta) {
      meta.getPersistentDataContainer().remove(KEY);
    }
  }
}
