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

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class ExclusionTagTest {

  @ParameterizedTest
  @ValueSource(strings = {
      "{\"minecraft:custom_data\":{\"ultrarepair:exclude\":1b},\"minecraft:damage\":37}",
      // The tag's presence is what matters, not its value.
      "{\"minecraft:custom_data\":{\"ultrarepair:exclude\":0b}}",
      "{'minecraft:custom_data': {'ultrarepair:exclude': 1b}}",
      "{\"minecraft:custom_name\":'}\"\\'{[',\"minecraft:custom_data\":{ids:[I;1,2],"
          + "PublicBukkitValues:{\"other:key\":1b},\"ultrarepair:exclude\":1b}}"
  })
  void findsRawTag(String components) {
    assertTrue(ExclusionTag.hasRawTag(components));
  }

  @ParameterizedTest
  @ValueSource(strings = {
      "{}",
      "{\"minecraft:custom_data\":{\"ultrarepair:exclude2\":1b}}",
      "{\"minecraft:custom_data\":{PublicBukkitValues:{\"ultrarepair:exclude\":1b}}}",
      "{\"minecraft:custom_data\":{list:[{\"ultrarepair:exclude\":1b}]}}",
      "{\"minecraft:custom_data\":{text:'\"ultrarepair:exclude\":1b'}}",
      "{\"minecraft:custom_data\":{},\"minecraft:other\":{\"ultrarepair:exclude\":1b}}",
      "{\"minecraft:custom_name\":'\"minecraft:custom_data\":{\"ultrarepair:exclude\":1b}'}",
      "{\"minecraft:lore\":[\"{\\\"minecraft:custom_data\\\":{\\\"ultrarepair:exclude\\\":1b}}\"]}"
  })
  void ignoresLookalikes(String components) {
    assertFalse(ExclusionTag.hasRawTag(components));
  }
}
