{
  "type": "test",
  "tags": [],
  "help": null,
  "prune": false
}
A test runs every `SetUp` from the outermost suite down to its own suite, outer first, and then the test. Every `TearDown` on that path runs after the test, inner first. A level with no `SetUp` or `TearDown` is skipped. The inner `SetUp` does not import: `test slim` exists only because the outer `SetUp` ran.

| Library |
| --- |
| page driver |
| echo fixture |

| script | page driver |
| --- | --- |
| given page | Stacked | with content | ${SUT_PATH}<br> |
| given page | Stacked.SetUp | with content | \| import \|<br>\| --- \|<br>\| agnesse.fixtures \|<br>\| agnesse.slim.test \|<br><br>\| script \| echo fixture \|<br>\| --- \|<br>\| check \| echo \| outer setup \| outer setup \| |
| given page | Stacked.TearDown | with content | \| script \| echo fixture \|<br>\| --- \|<br>\| check \| echo \| outer teardown \| outer teardown \| |
| given page | Stacked.Mid | with content | mid |
| given page | Stacked.Mid.SetUp | with content | \| script \| echo fixture \|<br>\| --- \|<br>\| check \| echo \| mid setup \| mid setup \| |
| given page | Stacked.Mid.TearDown | with content | \| script \| echo fixture \|<br>\| --- \|<br>\| check \| echo \| mid teardown \| mid teardown \| |
| given page | Stacked.Mid.Inner | with content | inner |
| given page | Stacked.Mid.Inner.SetUp | with content | \| script \| echo fixture \|<br>\| --- \|<br>\| check \| echo \| inner setup \| inner setup \| |
| given page | Stacked.Mid.Inner.TearDown | with content | \| script \| echo fixture \|<br>\| --- \|<br>\| check \| echo \| inner teardown \| inner teardown \| |
| given page | Stacked.Mid.Inner.Leaf | with content | \| script \| test slim \|<br>\| --- \|<br>\| check \| echo string \| full leaf \| full leaf \| |
| make a test page | Stacked.Mid.Inner.Leaf |
| given page | Gap | with content | ${SUT_PATH}<br> |
| given page | Gap.SetUp | with content | \| import \|<br>\| --- \|<br>\| agnesse.fixtures \|<br>\| agnesse.slim.test \|<br><br>\| script \| echo fixture \|<br>\| --- \|<br>\| check \| echo \| gap outer setup \| gap outer setup \| |
| given page | Gap.TearDown | with content | \| script \| echo fixture \|<br>\| --- \|<br>\| check \| echo \| gap outer teardown \| gap outer teardown \| |
| given page | Gap.Mid | with content | mid |
| given page | Gap.Mid.TearDown | with content | \| script \| echo fixture \|<br>\| --- \|<br>\| check \| echo \| gap mid teardown \| gap mid teardown \| |
| given page | Gap.Mid.Inner | with content | inner |
| given page | Gap.Mid.Inner.SetUp | with content | \| script \| echo fixture \|<br>\| --- \|<br>\| check \| echo \| gap inner setup \| gap inner setup \| |
| given page | Gap.Mid.Inner.TearDown | with content | \| script \| echo fixture \|<br>\| --- \|<br>\| check \| echo \| gap inner teardown \| gap inner teardown \| |
| given page | Gap.Mid.Inner.Leaf | with content | \| script \| test slim \|<br>\| --- \|<br>\| check \| echo \| gap leaf \| gap leaf \| |
| make a test page | Gap.Mid.Inner.Leaf |
| page | Stacked.Mid.Inner.Leaf?test&format=json | should match | outer setup.*mid setup.*inner setup.*full leaf.*inner teardown.*mid teardown.*outer teardown |
| page | Gap.Mid.Inner.Leaf?test&format=json | should match | gap outer setup.*gap inner setup.*gap leaf.*gap inner teardown.*gap mid teardown.*gap outer teardown |
| page | Gap.Mid.Inner.Leaf?test&format=json | should not contain | gap mid setup |
