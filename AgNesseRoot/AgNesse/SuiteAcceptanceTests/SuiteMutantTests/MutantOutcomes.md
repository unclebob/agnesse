{
  "type": "test",
  "tags": [],
  "help": null,
  "prune": false
}
A killed mutant is a passing page. A surviving mutant is a failing page. Exceptions stay errors. A mutant with no assertions survives.

| script | command run |
| --- | --- |
| page; | MutantAlone.Killed | mutant | \| script \| agnesse.fixtures.EchoFixture \|<br>\| --- \| --- \| --- \|<br>\| check \| echo \| hello \| goodbye \| |
| page; | MutantAlone.Survived | mutant | \| script \| agnesse.fixtures.EchoFixture \|<br>\| --- \| --- \| --- \|<br>\| check \| echo \| hello \| hello \| |
| page; | MutantAlone.Empty | mutant | . |
| page; | MutantAlone.Boom | mutant | \| script \| agnesse.testutil.ErrorFixture \|<br>\| --- \| --- \|<br>\| error \| |
| check | exit for | MutantAlone.Killed?test | 0 |
| ensure | output contains | "status": "killed" |
| ensure | output contains | "status": "fail" |
| check | exit for | MutantAlone.Survived?test | 1 |
| ensure | output contains | "status": "survived" |
| ensure | output contains | "status": "pass" |
| check | exit for | MutantAlone.Empty?test | 1 |
| ensure | output contains | "status": "survived" |
| check | exit for | MutantAlone.Boom?test | 1 |
| ensure | output contains | "status": "error" |
