{
  "type": "suite",
  "tags": [],
  "help": null,
  "prune": false
}
## `SetUp` and `TearDown`

**`SetUp` and `TearDown` apply only to pages that have the *Test* attribute set.** A test runs every ancestor `SetUp`, outer first, then the test, then every ancestor `TearDown`, inner first. A level with no `SetUp` or `TearDown` is skipped. [PageHeader and PageFooter](.AgNesse.SuiteAcceptanceTests.SuiteWikiPageResponderTests) still use the nearest page only.

Any tables that you want executed **before** every Test page should go in `SetUp`.
Any tables that you want executed **after** every Test page should go in `TearDown`.
---

```agnesse
contents
```
