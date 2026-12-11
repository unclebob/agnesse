{
  "type": "test",
  "tags": [],
  "help": null,
  "prune": false
}
# A Python gate speaks Slim

One connection carries the sequence, including a pipe on port `1`. A `lanes` instruction runs each branch on its own thread. `safe` books the seat once.

```agnesse
define COMMAND_PATTERN
python3 slim/python/slim.py
```

```agnesse
define SLIM_PORT
1
```

| sequence:gate.Gate |
| --- |
| trials | 4 |
| steps | 1..3 |
| seed | 1 |
| state | phase=new |
| command | when | next | result? | phase? |
| open | phase=new | phase=open | ok | open |
| block | phase=open | phase=blocked | ok | blocked |
| release | phase=open | phase=released | ok | released |
| release | phase=blocked | | refused | blocked |

| sequence:gate.Gate | safe |
| --- |
| trials | 2 |
| threads | 2..2 |
| prefix | 0..0 |
| steps | 1..1 |
| seed | 1 |
| state | seats=1 |
| command | when | next | result? |
| book | seats=1 | seats=0 | booked |
| book | seats=0 | | full |
