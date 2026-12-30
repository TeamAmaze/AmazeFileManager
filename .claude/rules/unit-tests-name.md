---
title: Unit tests name
---

Unit tests names should be enclosed in backticks and include a few full words explaining what the
test actually validates. The function name should not repeat information inferable from the
package name or the class name.

```kt
@Test
fun `test restore after deletion`() {
  // ...
}
```