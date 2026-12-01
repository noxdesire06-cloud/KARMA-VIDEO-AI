extends RefCounted
class_name KarmaBoardApproval

# Review actual generated PNGs. Approval is tied to their exact contents.
var _approved: Dictionary = {}
var _reviewed: Dictionary = {}

func prepare(schedule: Dictionary, folder: String, sheet: String) -> Dictionary:
	_approved.clear()
	_reviewed.clear()
	var review := ReferencePoseReview.prepare(schedule, folder, sheet)
	if not review.get("ok", false):
		return review
	var checked := ReferenceKeyframeImporter.inspect(schedule, folder)
	if not checked.get("ok", false):
		return checked
	for path in checked["paths"]:
		_reviewed[path] = FileAccess.get_sha256(path)
	return review

func approve() -> bool:
	_approved.clear()
	if _reviewed.is_empty():
		return false
	for path in _reviewed:
		if not FileAccess.file_exists(path) or FileAccess.get_sha256(path) != _reviewed[path]:
			return false
	_approved = _reviewed.duplicate()
	return true

func invalidate() -> void:
	_approved.clear()
	_reviewed.clear()

func approved_frames() -> Dictionary:
	if _approved.is_empty():
		return {"ok": false, "error": "approval_required"}
	var paths: Array[String] = []
	for path in _approved:
		if not FileAccess.file_exists(path) or FileAccess.get_sha256(path) != _approved[path]:
			invalidate()
			return {"ok": false, "error": "keyframe_changed"}
		paths.append(path)
	return {"ok": true, "paths": paths, "requires_motion_render": true}
