{
  "type": "test",
  "tags": [],
  "help": null,
  "prune": false
}
`?mutants` on a parent test page runs that page and its descendant mutant pages. `?test` still runs the parent alone. A mutant still runs on its own with `?test`.

| script | command run |
| --- | --- |
| page; | ParentCase | test | \| script \| agnesse.fixtures.EchoFixture \|<br>\| --- \| --- \| --- \|<br>\| check \| echo \| hello \| hello \| |
| page; | ParentCase.Killed | mutant | \| script \| agnesse.fixtures.EchoFixture \|<br>\| --- \| --- \| --- \|<br>\| check \| echo \| hello \| goodbye \| |
| page; | ParentCase.Nested | test | \| script \| agnesse.fixtures.EchoFixture \|<br>\| --- \| --- \| --- \|<br>\| check \| echo \| hello \| hello \| |
| check | exit for | ParentCase?test | 0 |
| ensure | output contains | ParentCase |
| reject | output contains | ParentCase.Killed |
| reject | output contains | ParentCase.Nested |
| check | exit for | ParentCase?mutants | 0 |
| ensure | output contains | ParentCase |
| ensure | output contains | ParentCase.Killed |
| ensure | output contains | ParentCase.Nested |
| ensure | output contains | "status": "killed" |
| check | exit for | ParentCase.Killed?test | 0 |
| ensure | output contains | "status": "killed" |
