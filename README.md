
## Deadlock

Deadlock is a situation where two or more threads wait forever.

### Classic Transaction Example
* Transaction A holds Resource 1 and needs Resource 2.
* Transaction B holds Resource 2 and needs Resource 1.

### A Hospital Bed Deadlock Example
Consider a nurse moving Patient A from Bed 1 to Bed 2 while simultaneously moving Patient B from Bed 2 to Bed 1. Both threads operate on the exact same two shared resources: Bed 1 and Bed 2.

### Wait Cycle (Circular Wait)
* Thread 1 (Moving Patient A: Bed 1 to Bed 2): Holds the lock on Bed 1 first, then needs the lock on Bed 2.
* Thread 2 (Moving Patient B: Bed 2 to Bed 1): Holds the lock on Bed 2 first, then needs the lock on Bed 1.