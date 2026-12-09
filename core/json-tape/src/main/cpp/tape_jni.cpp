// flattens a simdjson DOM into two flat buffers the jvm can walk without crossing jni per field
#include <jni.h>

#include <cstdint>
#include <cstring>
#include <string>
#include <string_view>
#include <vector>

#include "simdjson.h"

namespace {

    using simdjson::dom::element;
    using simdjson::dom::element_type;

    enum : int32_t {
        T_NULL = 0,
        T_FALSE = 1,
        T_TRUE = 2,
        T_INT = 3,
        T_LONG = 4,
        T_DOUBLE = 5,
        T_STRING = 6,
        T_ARRAY = 7,
        T_OBJECT = 8,
    };

    struct TapeBuilder {
        std::vector<int32_t> tape;
        std::string pool;

        int32_t addString(std::string_view value) {
            auto offset = static_cast<int32_t>(pool.size());
            pool.append(value.data(), value.size());
            return offset;
        }

        void emitString(std::string_view value) {
            tape.push_back(T_STRING);
            tape.push_back(addString(value));
            tape.push_back(static_cast<int32_t>(value.size()));
        }

        void emitInt(int64_t value) {
            if (value >= INT32_MIN && value <= INT32_MAX) {
                tape.push_back(T_INT);
                tape.push_back(static_cast<int32_t>(value));
                return;
            }
            tape.push_back(T_LONG);
            tape.push_back(static_cast<int32_t>(static_cast<uint64_t>(value) >> 32));
            tape.push_back(static_cast<int32_t>(value & 0xFFFFFFFF));
        }

        void emitDouble(double value) {
            uint64_t bits;
            std::memcpy(&bits, &value, sizeof(bits));
            tape.push_back(T_DOUBLE);
            tape.push_back(static_cast<int32_t>(bits >> 32));
            tape.push_back(static_cast<int32_t>(bits & 0xFFFFFFFF));
        }

        bool emit(element value);
    };

    bool TapeBuilder::emit(element value) {
        switch (value.type()) {
            case element_type::NULL_VALUE:
                tape.push_back(T_NULL);
                return true;
            case element_type::BOOL: {
                bool result = false;
                if (value.get_bool().get(result) != simdjson::SUCCESS) return false;
                tape.push_back(result ? T_TRUE : T_FALSE);
                return true;
            }
            case element_type::INT64: {
                int64_t result = 0;
                if (value.get_int64().get(result) != simdjson::SUCCESS) return false;
                emitInt(result);
                return true;
            }
            case element_type::UINT64: {
                uint64_t result = 0;
                if (value.get_uint64().get(result) != simdjson::SUCCESS) return false;
                if (result <= static_cast<uint64_t>(INT64_MAX)) {
                    emitInt(static_cast<int64_t>(result));
                } else {
                    // only huge ids/sizes land here, keep them as doubles rather than failing
                    emitDouble(static_cast<double>(result));
                }
                return true;
            }
            case element_type::DOUBLE: {
                double result = 0;
                if (value.get_double().get(result) != simdjson::SUCCESS) return false;
                emitDouble(result);
                return true;
            }
            case element_type::STRING: {
                std::string_view result;
                if (value.get_string().get(result) != simdjson::SUCCESS) return false;
                emitString(result);
                return true;
            }
            case element_type::BIGINT: {
                // parser.number_as_string(true) only, not used by us, but never crash
                std::string_view result;
                if (value.get_string().get(result) != simdjson::SUCCESS) return false;
                emitString(result);
                return true;
            }
            case element_type::ARRAY: {
                simdjson::dom::array array;
                if (value.get_array().get(array) != simdjson::SUCCESS) return false;
                tape.push_back(T_ARRAY);
                tape.push_back(static_cast<int32_t>(array.size()));
                for (element child: array) {
                    if (!emit(child)) return false;
                }
                return true;
            }
            case element_type::OBJECT: {
                simdjson::dom::object object;
                if (value.get_object().get(object) != simdjson::SUCCESS) return false;
                tape.push_back(T_OBJECT);
                tape.push_back(static_cast<int32_t>(object.size()));
                for (auto field: object) {
                    tape.push_back(addString(field.key));
                    tape.push_back(static_cast<int32_t>(field.key.size()));
                    if (!emit(field.value)) return false;
                }
                return true;
            }
        }
        return false;
    }

    simdjson::dom::parser &threadParser() {
        static thread_local simdjson::dom::parser parser;
        return parser;
    }

    jobjectArray failure(JNIEnv *env, const char *message) {
        jclass objectClass = env->FindClass("java/lang/Object");
        if (objectClass == nullptr) return nullptr;
        jobjectArray result = env->NewObjectArray(3, objectClass, nullptr);
        if (result == nullptr) return nullptr;
        jstring error = env->NewStringUTF(message);
        env->SetObjectArrayElement(result, 2, error);
        return result;
    }

} // namespace

extern "C" JNIEXPORT jobjectArray JNICALL
Java_paige_navic_core_jsontape_SimdjsonTape_nativeParse(JNIEnv *env, jobject, jbyteArray data) {
    if (data == nullptr) return failure(env, "null body");

    auto length = static_cast<size_t>(env->GetArrayLength(data));
    simdjson::padded_string padded(length);
    env->GetByteArrayRegion(data, 0, static_cast<jsize>(length),
            reinterpret_cast<jbyte *>(padded.data()));
    // padded_string zero-fills its tail, so simdjson's 64 byte over-read is safe

    element root;
    auto error = threadParser().parse(padded).get(root);
    if (error != simdjson::SUCCESS) {
        return failure(env, simdjson::error_message(error));
    }

    TapeBuilder builder;
    // rough guess: one word per two bytes of json
    builder.tape.reserve(length / 2 + 16);
    if (!builder.emit(root)) {
        return failure(env, "unsupported json value");
    }

    jintArray tape = env->NewIntArray(static_cast<jsize>(builder.tape.size()));
    if (tape == nullptr) return nullptr;
    env->SetIntArrayRegion(tape, 0, static_cast<jsize>(builder.tape.size()),
            reinterpret_cast<const jint *>(builder.tape.data()));

    auto poolSize = static_cast<jsize>(builder.pool.size());
    jbyteArray pool = env->NewByteArray(poolSize);
    if (pool == nullptr) return nullptr;
    if (poolSize > 0) {
        env->SetByteArrayRegion(pool, 0, poolSize,
                reinterpret_cast<const jbyte *>(builder.pool.data()));
    }

    jclass objectClass = env->FindClass("java/lang/Object");
    jobjectArray result = env->NewObjectArray(3, objectClass, nullptr);
    env->SetObjectArrayElement(result, 0, tape);
    env->SetObjectArrayElement(result, 1, pool);
    return result;
}
