{
  "type": "test",
  "tags": [],
  "help": null,
  "prune": false
}
# Mutant pages

`"type": "mutant"` is a test for mutation testing. It runs on its own and in a suite, with the same `SetUp`, `TearDown`, and `ScenarioLibrary` pages as a test.

If an assertion fails, the mutant is killed. That is a passing outcome, and the page status is `"killed"`. If every assertion passes, the mutant survived. That is a failing outcome, and the page status is `"survived"`. A mutant with no assertions survives. An exception stays `"error"`.

Cells keep their normal pass and fail colors. The test summary and the suite row use a lighter green for killed and a lighter red for survived. A killed mutant counts as a right page. A surviving mutant counts as a wrong page and is a failed page for the exit code.

| script | command run |
| --- | --- |
| page; | GuideMutant.Killed | mutant | \| script \| agnesse.fixtures.EchoFixture \|<br>\| --- \| --- \| --- \|<br>\| check \| echo \| hello \| goodbye \| |
| page; | GuideMutant.Survived | mutant | \| script \| agnesse.fixtures.EchoFixture \|<br>\| --- \| --- \| --- \|<br>\| check \| echo \| hello \| hello \| |
| check | exit for | GuideMutant.Killed?test | 0 |
| ensure | output contains | "status": "killed" |
| check | exit for | GuideMutant.Survived?test | 1 |
| ensure | output contains | "status": "survived" |
