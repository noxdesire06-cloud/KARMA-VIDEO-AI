extends SceneTree

func _initialize() -> void:
	var a := MotionPlanner.pose("dance", 0.0)
	var b := a.duplicate(true)
	b["right_hand"] = Vector2(0.7, -1.0)
	var keys := [{"frame_index": 0, "pose": a}, {"frame_index": 119, "pose": b}]
	var result := KarmaPoseTimeline.build(keys, 5.0, 24)
	assert(result.get("ok", false))
	assert(result["frames"].size() == 120)
	assert(result["frames"][0]["pose"]["right_hand"].is_equal_approx(a["right_hand"]))
	assert(result["frames"][119]["pose"]["right_hand"].is_equal_approx(b["right_hand"]))
	assert(result["frames"][60]["pose"]["right_hand"].is_equal_approx(a["right_hand"].lerp(b["right_hand"], 60.0 / 119.0)))
	assert(not result["video_ready"])
	assert(not KarmaPoseTimeline.build([], 5.0, 24)["ok"])
	assert(not KarmaPoseTimeline.build(keys, 4.0, 24)["ok"])
	assert(not KarmaPoseTimeline.build([keys[1], keys[0]], 5.0, 24)["ok"])
	print("KARMA_POSE_TIMELINE_OK")
	quit(0)
