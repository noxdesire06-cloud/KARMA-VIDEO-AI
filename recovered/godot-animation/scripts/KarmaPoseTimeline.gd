extends RefCounted
class_name KarmaPoseTimeline

# Interpolate joint coordinates, not image pixels. A renderer is required.
static func build(keys: Array, duration: float, fps: int = 24) -> Dictionary:
	if duration <= 0.0 or duration > 300.0 or fps < 1 or fps > 60:
		return {"ok": false, "error": "invalid_duration_or_fps"}
	var count := ceili(duration * fps)
	if keys.size() < 2 or count < 2:
		return {"ok": false, "error": "insufficient_keyposes"}
	var previous := -1
	for key in keys:
		if not key is Dictionary or not key.has("frame_index") or not key.has("pose"):
			return {"ok": false, "error": "invalid_keypose"}
		var index := int(key["frame_index"])
		if index <= previous or index >= count:
			return {"ok": false, "error": "invalid_key_order"}
		previous = index
		if not key["pose"] is Dictionary:
			return {"ok": false, "error": "invalid_pose"}
		for joint in MotionPlanner.JOINTS:
			if not key["pose"].get(joint) is Vector2:
				return {"ok": false, "error": "missing_joint", "joint": joint}
	if int(keys[0]["frame_index"]) != 0 or previous != count - 1:
		return {"ok": false, "error": "missing_boundary_pose"}
	var frames: Array[Dictionary] = []
	var segment := 0
	for i in range(count):
		while segment < keys.size() - 2 and i > int(keys[segment + 1]["frame_index"]):
			segment += 1
		var a: Dictionary = keys[segment]
		var b: Dictionary = keys[segment + 1]
		var u := float(i - int(a["frame_index"])) / float(int(b["frame_index"]) - int(a["frame_index"]))
		var pose: Dictionary = {}
		for joint in MotionPlanner.JOINTS:
			var start: Vector2 = a["pose"][joint]
			pose[joint] = start.lerp(b["pose"][joint], u)
		pose["body_rotation"] = lerp_angle(float(a["pose"].get("body_rotation", 0.0)), float(b["pose"].get("body_rotation", 0.0)), u)
		frames.append({"frame_index": i, "time": float(i) / fps, "pose": pose})
	return {"ok": true, "frames": frames, "fps": fps, "requires_renderer": true, "video_ready": false}
