#pragma once

#include "stable-diffusion.h"
#include <cstdint>
#include <memory>
#include <stdexcept>
#include <string>
#include <vector>

namespace karma {

inline void require(sd_status_t status) {
    if (status != SD_STATUS_OK) {
        const auto* error = sd_get_last_error();
        throw std::runtime_error(error && *error ? error : "Stable Diffusion a échoué.");
    }
}

using Context = std::unique_ptr<sd_ctx_t, decltype(&sd_ctx_free)>;
using Options = std::unique_ptr<sd_opt_t, decltype(&sd_opt_free)>;
using Tensor = std::unique_ptr<sd_tensor_t, decltype(&sd_tensor_free)>;
using Result = std::unique_ptr<sd_result_t, decltype(&sd_result_free)>;

inline Context open(const std::string& file, int threads) {
    Options options(sd_ctx_opt_create(), sd_opt_free);
    require(sd_opt_set_string(options.get(), "model_path", file.c_str()));
    require(sd_opt_set_int(options.get(), "n_threads", threads));
    require(sd_opt_set_bool(options.get(), "enable_mmap", true));
    sd_ctx_t* context = nullptr;
    require(sd_ctx_create(options.get(), &context));
    return Context(context, sd_ctx_free);
}

inline Options generation_options(int width, int height, const std::string& prompt, int seed, int steps) {
    Options options(sd_img_gen_opt_create(), sd_opt_free);
    require(sd_opt_set_string(options.get(), "prompt", prompt.c_str()));
    require(sd_opt_set_string(options.get(), "negative_prompt", "duplicate subject, extra limbs, multiple panels, text, watermark"));
    require(sd_opt_set_int(options.get(), "width", width));
    require(sd_opt_set_int(options.get(), "height", height));
    require(sd_opt_set_int(options.get(), "sample.steps", steps));
    require(sd_opt_set_int(options.get(), "seed", seed));
    return options;
}

inline std::vector<uint8_t> render(sd_ctx_t* context, const Options& options, int width, int height) {
    sd_result_t* raw_result = nullptr;
    require(sd_generate_image(context, options.get(), &raw_result));
    Result result(raw_result, sd_result_free);
    const auto* output = sd_result_get_image(result.get(), 0);
    const size_t expected = static_cast<size_t>(width) * height * 3;
    if (!output || sd_tensor_type(output) != SD_TENSOR_U8 || sd_tensor_rank(output) != 3 ||
        sd_tensor_dim(output, 0) != 3 || sd_tensor_dim(output, 1) != width ||
        sd_tensor_dim(output, 2) != height || sd_tensor_byte_size(output) != expected) {
        throw std::runtime_error("Format inattendu du moteur local.");
    }
    const auto* rgb = static_cast<const uint8_t*>(sd_tensor_data(output));
    return {rgb, rgb + expected};
}

inline std::vector<uint8_t> generate(sd_ctx_t* context, int edge, const std::string& prompt, int seed, int steps) {
    if (!context || edge < 256 || edge > 512 || edge % 64 != 0)
        throw std::invalid_argument("Dimensions locales invalides.");
    return render(context, generation_options(edge, edge, prompt, seed, steps), edge, edge);
}

inline std::vector<uint8_t> edit(sd_ctx_t* context, const std::vector<uint8_t>& rgb,
                                 const std::vector<uint8_t>& mask, int width, int height,
                                 const std::string& prompt, int seed, int steps, double strength) {
    const size_t pixels = static_cast<size_t>(width) * height;
    if (!context || width < 64 || height < 64 || width > 512 || height > 512 ||
        rgb.size() != pixels * 3 || mask.size() != pixels) {
        throw std::invalid_argument("Dimensions locales invalides.");
    }
    const int64_t image_shape[] = {3, width, height}, mask_shape[] = {1, width, height};
    Tensor image(sd_tensor_create(SD_TENSOR_U8, 3, image_shape, rgb.data(), rgb.size()), sd_tensor_free);
    Tensor area(sd_tensor_create(SD_TENSOR_U8, 3, mask_shape, mask.data(), mask.size()), sd_tensor_free);
    if (!image || !area) throw std::runtime_error("Image ou masque illisible.");
    auto options = generation_options(width, height, prompt, seed, steps);
    require(sd_opt_set_tensor(options.get(), "init_image", image.get()));
    require(sd_opt_set_tensor(options.get(), "mask_image", area.get()));
    require(sd_opt_set_float(options.get(), "strength", strength));
    auto generated = render(context, options, width, height);
    std::vector<uint8_t> composited = rgb;
    for (size_t i = 0; i < pixels; ++i) {
        if (!mask[i]) continue;
        for (size_t c = 0; c < 3; ++c) composited[3 * i + c] = generated[3 * i + c];
    }
    return composited;
}
}
