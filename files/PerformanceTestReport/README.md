# Performance test scenes

## Beyond Dimensions only

On the left, 32 Network Interfaces with pushing turned on send dirt into Mekanism pipes. The pipes return the dirt to the
network through Dimensional Network Pathways.

At the top right are 32 Dimensional Network Pathways. 16 Mekanism pipes and 16 vanilla hoppers pull items out of them and
pass the items to Network Interfaces, which send them back to the network.

The scene uses 64 Dimensional Network Pathways, 64 Network Interfaces, 48 Mekanism pipes and 16 vanilla hoppers.

The Beyond Dimensions screen was opened after the test started, to measure how the screen keeps in sync as well.

![Beyond Dimensions only](./beyond_dimensions_test_scene.png "Beyond Dimensions only")

---

## AE2 with Beyond Dimensions

The channel limit was turned off for this test.

The ME Drive is to the right of the ME Controller, hidden in the picture. It holds one Dimensional ME Storage Cell as the only
storage.

At the top left are 32 ME Interfaces. Each one has only its first slot set to 64 dirt. Mekanism pipes pull the dirt out and
pass it to the ME Interfaces below, which return it to the ME system and so to the network.

At the top right are 32 ME Export Buses, full of Acceleration Cards and set to dirt. The Mekanism pipes are passive here. They
receive the dirt and pass it to the ME Interfaces below, which return it to the ME system and so to the network.

The scene uses 96 ME Interfaces, 32 ME Export Buses and 64 Mekanism pipes.

The wireless terminal was opened after the test started, to measure how the screen keeps in sync as well.

The scene for AE2 alone differs in one way: 21 64k storage cells replace the Dimensional ME Storage Cell, and 2 more ME Drives
hold them.

![AE2 test scene](./ae2_test_scene.png "AE2 test scene")
