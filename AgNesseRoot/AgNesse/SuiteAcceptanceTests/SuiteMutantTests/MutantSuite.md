{
  "type": "test",
  "tags": [],
  "help": null,
  "prune": false
}
A suite counts a killed mutant as a right page and a surviving mutant as a wrong page. `SetUp` still runs on a mutant.

| script | command run |
| --- | --- |
| page; | MutantMix | suite | . |
| page; | MutantMix.SetUp | test-adjunct | \| script \| agnesse.fixtures.EchoFixture \|<br>\| --- \| --- \| --- \|<br>\| check \| echo \| setup \| setup \| |
| page; | MutantMix.Killed | mutant | \| script \| agnesse.fixtures.EchoFixture \|<br>\| --- \| --- \| --- \|<br>\| check \| echo \| hello \| goodbye \| |
| page; | MutantMix.Survived | mutant | \| script \| agnesse.fixtures.EchoFixture \|<br>\| --- \| --- \| --- \|<br>\| check \| echo \| hello \| hello \| |
| page; | MutantMix.Ordinary | test | \| script \| agnesse.fixtures.EchoFixture \|<br>\| --- \| --- \| --- \|<br>\| check \| echo \| hello \| hello \| |
| check | exit for | MutantMix?suite | 1 |
| ensure | output contains | "status": "killed" |
| ensure | output contains | "status": "survived" |
| ensure | output contains | MutantMix.Survived |
| ensure | output contains | "failedPages" |
| ensure | output contains | "actual": "setup" |
| check | rerun failures | MutantMix?suite | 1 |
| ensure | output contains | MutantMix.Survived |
| reject | output contains | MutantMix.Killed |
| reject | output contains | MutantMix.Ordinary |
