#include "spatial/hrtf_engine.hpp"

#include <algorithm>
#include <cassert>
#include <cmath>
#include <cstddef>
#include <iostream>
#include <vector>

using DspMotor::Spatial::HrtfEngine;

int main(int argc, char** argv) {
    assert(argc == 2);

    HrtfEngine engine;
    assert(engine.init(argv[1]));
    assert(engine.ready());
    assert(engine.filterLength() > 0);

    std::vector<float> input(512 * 2, 0.0f);
    std::vector<float> output(input.size(), 0.0f);
    input[0] = 1.0f;
    input[1] = 1.0f;

    assert(engine.setPosition(0.0f, 0.0f));
    engine.process(input.data(), output.data(), 512);

    bool hasEnergy = false;
    for (float value : output) {
        assert(std::isfinite(value));
        if (std::abs(value) > 1.0e-7f) hasEnergy = true;
    }
    assert(hasEnergy);

    assert(engine.setPosition(90.0f, 0.0f));
    engine.process(input.data(), output.data(), 512);
    for (float value : output) assert(std::isfinite(value));

    assert(engine.setPosition(-90.0f, 0.0f));
    engine.process(input.data(), output.data(), 512);
    for (float value : output) assert(std::isfinite(value));

    assert(!engine.setPosition(181.0f, 0.0f));
    assert(!engine.setPosition(0.0f, 46.0f));

    engine.setCrossfade(false);
    engine.reset();
    std::fill(input.begin(), input.end(), 0.0f);
    engine.process(input.data(), output.data(), 512);
    for (float value : output) assert(std::abs(value) < 1.0e-7f);

    std::cout << "HRTF SOFA load, impulse, steering and reset tests passed\n";
    return 0;
}
