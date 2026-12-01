extends RefCounted
class_name KarmaSequenceGate

# Structural checks only: visual identity and meaningful motion require review.
static func inspect(folder: String, count: int, fps: int = 24) -> Dictionary:
	if not folder.begins_with("user://") or count < 2 or count > 18000 or fps < 1 or fps > 60:
		return {"ok": false, "error": "invalid_sequence"}
	var size := Vector2i.ZERO
	var hashes: Dictionary = {}
	var paths: Array[String] = []
	var last_hash := ""
	var repeated := 0
	var longest_hold := 0
	for i in range(count):
		var path := "%s/frame_%06d.png" % [folder, i]
		var img := Image.new()
		if not FileAccess.file_exists(path) or img.load(path) != OK or img.is_empty():
			return {"ok": false, "error": "missing_or_invalid_frame", "index": i}
		if i == 0:
			size = img.get_size()
		elif img.get_size() != size:
			return {"ok": false, "error": "dimension_mismatch", "index": i}
		var hash := _pixel_hash(img.get_data())
		hashes[hash] = true
		repeated = repeated + 1 if hash == last_hash else 1
		longest_hold = maxi(longest_hold, repeated)
		last_hash = hash
		paths.append(path)
	if hashes.size() < 2:
		return {"ok": false, "error": "static_sequence"}
	return {"ok": true, "paths": paths, "fps": fps, "width": size.x, "height": size.y,
		"unique_frames": hashes.size(), "longest_hold_frames": longest_hold,
		"requires_visual_review": true, "motion_verified": false, "video_ready": false}

static func _pixel_hash(bytes: PackedByteArray) -> String:
	var context := HashingContext.new()
	context.start(HashingContext.HASH_SHA256)
	context.update(bytes)
	return context.finish().hex_encode()
