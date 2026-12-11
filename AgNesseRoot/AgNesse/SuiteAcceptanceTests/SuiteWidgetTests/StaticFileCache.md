{
  "type": "test",
  "tags": [],
  "help": null,
  "prune": false
}
A stylesheet and a script under `files` tell the browser to revalidate. `Last-Modified` is still sent, so an unchanged file can answer 304.

| script | page driver |
| --- | --- |
| check | request page | files/agnesse/css/agnesse.css | 200 |
| ensure | content contains | Cache-Control: no-cache |
| ensure | content contains | Last-Modified: |
| check | request page | files/agnesse/javascript/agnesse.js | 200 |
| ensure | content contains | Cache-Control: no-cache |
| ensure | content contains | Last-Modified: |
