# Changelog

This file follows [Keep a Changelog](https://keepachangelog.com/en/1.1.0/).

## [Unreleased]

First public version.

### Added

- URDF and MJCF robot import, OBJ and STL objects, project files.
- PhysX physics with gravity, friction and grasping by contact.
- Collision checks for the robot, the ground and scene objects.
- MCP server over HTTP and stdio with 22 tools, including `grasp_object`, `place_object`, `get_scene_summary` and `wait_for_task`.
- Built-in AI panel for Google Gemini and OpenAI.
- Continuous and segmented motion playback, motion files.
- Live servo control through StandardFirmata and PCA9685, with E-stop.
- Servo zero setting (0 or 90 degrees, or a captured pose) for live sync and motion export, with a table of the resulting servo angles.
- Dark graphite color theme.
- Status bar with FPS, CPU, GPU and memory usage.
- File, Scene and Motion menus, with Ctrl+O, Ctrl+S and Ctrl+Shift+S for projects.
- Save Scene and Reset Scene in the Scene menu.
- Motion export for Arduino and Raspberry Pi.
