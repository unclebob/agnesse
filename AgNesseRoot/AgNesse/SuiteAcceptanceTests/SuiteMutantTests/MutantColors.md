{
  "type": "test",
  "tags": [],
  "help": null,
  "prune": false
}
Individual cells keep pass and fail. The test page and the suite row use killed and survived.

| script | page builder |
| --- | --- |
| line | \| script \| agnesse.fixtures.EchoFixture \| |
| line | \| --- \| --- \| --- \| |
| line | \| check \| echo \| hello \| goodbye \| |
| attributes | Mutant=true |
| markdown page | ColorKilled |

| script | page builder |
| --- | --- |
| line | \| script \| agnesse.fixtures.EchoFixture \| |
| line | \| --- \| --- \| --- \| |
| line | \| check \| echo \| hello \| hello \| |
| attributes | Mutant=true |
| markdown page | ColorSurvived |

| script | page builder |
| --- | --- |
| line | \| script \| agnesse.fixtures.EchoFixture \| |
| line | \| --- \| --- \| --- \| |
| line | \| check \| echo \| hello \| goodbye \| |
| attributes | Mutant=true |
| markdown page | ColorSuite.Killed |

| script | page builder |
| --- | --- |
| line | \| script \| agnesse.fixtures.EchoFixture \| |
| line | \| --- \| --- \| --- \| |
| line | \| check \| echo \| hello \| hello \| |
| attributes | Mutant=true |
| markdown page | ColorSuite.Survived |

| script | page driver |
| --- | --- |
| given page | ColorSuite | with content | mutants |
| make | ColorSuite | a suite page |
| check | request page | files/agnesse/css/agnesse.css | 200 |
| ensure | content contains | .killed { background: #dfd; } |
| ensure | content contains | .survived { background: #fdd; } |
| ensure | content contains | .pass { background: #cfc; } |
| ensure | content contains | .fail { background: #fcc; } |
| check | page | ColorKilled | has attribute | Mutant | true |
| check | request page | ColorKilled?test&format=json | 200 |
| ensure | content contains | "status":"killed" |
| ensure | content contains | "status":"fail" |

| script | result view |
| --- | --- |
| ensure | rendered result contains; | class="fail" |
| reject | rendered result contains; | class="killed" |

| script | page driver |
| --- | --- |
| check | request page | ColorSurvived?test&format=json | 200 |
| ensure | content contains | "status":"survived" |
| ensure | content contains | "status":"pass" |

| script | result view |
| --- | --- |
| ensure | rendered result contains; | class="pass" |
| reject | rendered result contains; | class="survived" |

| script | page driver |
| --- | --- |
| check | request page | ColorSuite?suite&format=json | 200 |
| reject | content contains | "status":"killed" |
| reject | content contains | "status":"survived" |
| check | request page | ColorSuite?mutants&format=json | 200 |
| ensure | content contains | "status":"killed" |
| ensure | content contains | "status":"survived" |
| check | request page | ColorKilled | 200 |
| ensure | content contains | ColorKilled?test |
| check | request page | ColorSuite | 200 |
| ensure | content contains | ColorSuite?mutants |
| ensure | content contains | accesskey="m" |
| ensure | content contains | Mousetrap.bind('m' |
