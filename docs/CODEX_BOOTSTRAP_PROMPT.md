# Project Description

This project is a modern air combat simulation game centered on information, sensing, tracking, networking, and electromagnetic warfare rather than on simple HP-based dogfighting.

The game should model 21st-century air combat as a contest over:
- detection
- classification
- track building
- sensor fusion
- datalink integrity
- missile support
- electronic warfare
- local temporary superiority in time and space

The player is not just flying an aircraft.
The player is operating inside a contested combat system where every emission, every track, every network node, and every decision window matters.

# Core Design Philosophy

This is not an arcade game with perfect information.
This is not a pure cockpit procedure simulator either.

It is a systems-driven combat simulation where:
- radar does not give perfect truth, only tracks with quality and uncertainty
- passive sensing is valuable because it reduces self-exposure
- active sensing is powerful but reveals the platform
- electronic warfare changes the quality of information rather than applying flat debuffs
- missiles depend on the sensing-and-support chain, not just launch range
- local superiority matters more than permanent global dominance

# What the Game Is Really About

At its core, the game is about building and protecting your own combat picture while degrading the enemy's picture.

That means the player should constantly face tradeoffs such as:
- radiate more vs stay hidden
- trust remote cueing vs verify with own sensors
- shoot now vs improve track quality first
- use jamming vs increase exposure
- commit to attack vs abort because the picture is collapsing

Victory should often come from creating a short-lived local advantage:
- a brief track-quality advantage
- a temporary jamming advantage
- a survivable missile-support window
- a networked kill opportunity
- a successful denial of the enemy's sensing chain

# Dogfighting and Extreme Outcomes

Close-range dogfighting is allowed in this game.
Within-visual-range combat is allowed.
High-angle merges, chaotic close-range maneuvering, and even catastrophic mid-air collisions are allowed.

However, these are not the primary design center.
They are outcomes that can emerge when:
- long-range detection fails
- tracks collapse
- jamming and deception break situational awareness
- players overcommit
- formations compress into chaotic close engagement
- pilots make bad decisions under uncertainty

In other words:
dogfighting is possible,
ramming/collision is possible,
mutual kill is possible,
but the simulation should not assume that every engagement naturally becomes a turning fight.

# Desired Player Experience

The player should feel that:
- information is incomplete
- every contact has uncertainty
- every emission has a cost
- every shot depends on more than just raw range
- surviving and winning often depend on timing, picture quality, and coordination

The player should feel smart for:
- managing emissions well
- building reliable tracks
- using passive information effectively
- coordinating with remote sensors and teammates
- exploiting short windows of advantage
- denying the enemy a stable picture

# Desired Technical Feel

The simulation should feel modern, not retro.

Modern means:
- networked combat matters
- sensor fusion matters
- passive and offboard cueing matter
- EW matters
- local electromagnetic superiority matters
- uncertainty matters
- degraded and denied conditions matter

# What I Want From the System

I want a modular, data-driven, component-based simulation architecture that can model:
- radar search and tracking
- passive RF detection
- track quality and staleness
- uncertainty and covariance
- sensor fusion
- datalinked shared tracks
- EMCON and exposure
- jamming and deception
- missile guidance support chains
- local superiority windows

I do not want a fake "modern air combat skin" wrapped around a simple arcade lock-and-fire model.

# What I Do Not Want

I do not want:
- perfect allied information by default
- radar that instantly reveals exact truth
- missiles as independent dice rolls after launch
- EW as a single generic debuff button
- combat that always degenerates into the same turning fight
- systems that ignore exposure, staleness, or track quality

# Summary

This game should simulate modern air combat as a battle over picture, timing, and controllable uncertainty.

It should allow:
- BVR combat
- WVR dogfighting
- failed intercepts
- lost tracks
- sudden merges
- missile support collapse
- catastrophic close-range mistakes
- even rare collision-based mutual kills

But its primary identity must remain:
a modern air combat simulation about sensing, tracking, networking, and electromagnetic contest.
