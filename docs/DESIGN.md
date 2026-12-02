# Design notes

The surveyor at 41 Mid Dural Road uses a wheelchair. The phone is in the hand or on a mount while seated. Milestone 4 must not depend on a step detector.

## Phone height

The default phone height for RTT slant is **0.8 m** (`RttCalibration.DEFAULT_PHONE_HEIGHT_M`). That is a seated phone in the hand or on a mount. Change it under **Settings** or in the RTT lab field **Phone height (m)**. The live dot and **I'm here** captures use the saved value.

The earlier MDRAP1 check (3.81 m under the AP, 8.69 m at about 5 m horizontal) assumed a phone near 1 m. That remains a description of that measurement. New captures use 0.8 m unless the setting is changed.

## Calibration taps

A calibration tap is any reachable spot on the map. It must not require stopping under an access point or standing up.

The true range is the 3D slant from the tapped map position to the access point:

- phone plan coordinates from the tap
- phone z = the editable phone height (default 0.8 m)

On the map, **I'm here** then a tap on any reachable floor spot starts the capture. With **Hands-free capture** on (the default), the phone averages for the **Hold still (seconds)** interval, then vibrates and plays a short tone. The surveyor does not stand under an access point or reach a high control.
- access point plan coordinates and stored z (2.4 m ceiling, 1.7 m on the outside garage wall)

`range_true = a * range_meas + b` is still fit per BSSID from two or more of those slants. One distance, including a spot directly under a radio, is not required.

## Milestone 3

Heat maps on the floor plan or satellite: per access point and band, strongest access point, and dead zone at −75 dBm. Fingerprint taps at known map spots, several scans per tap. No step counting.

## Milestone 4 motion model

Default mode is the wheelchair. A step detector is an optional mode for someone walking, and it stays off unless that mode is selected.

Wheelchair propagation:

- Heading comes from the rotation vector (gyro-aided). It is a soft prior on direction, not a constraint the particle must follow.
- The accelerometer distinguishes moving from still. While still, speed stays near zero. While moving, particles keep a velocity.
- Particles propagate with a constant-velocity model. Process noise is a random walk on position and speed so a wrong velocity can die out.
- Speed is learned from successive position fixes (RTT and fingerprint), not from step length. The learned value is kept inside about 0.5–1.2 m/s. A fix that jumps the estimate forward over a known time sets the speed the next prediction uses.
- **Mobility: wheelchair** is on by default. While it is on, `motionModel(wheelchair = true)` is `WheelchairMotion` and `usesStepDetector` is false. `WalkerStepMotion.onStep` is only for the optional walking mode.

GPS remains a low-weight constraint indoors and a strong one in the paddock. RTT and fingerprints constrain the particles wherever those measurements exist. The filter does not wait for a step event.
