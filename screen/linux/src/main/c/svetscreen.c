/*
 * Захват экрана Linux для ambi-svet: XDG Desktop Portal (ScreenCast) + PipeWire.
 *
 * Порядок вызовов: svet_screen_create -> svet_screen_start -> svet_screen_copy_frame... -> svet_screen_destroy.
 * svet_screen_cancel можно вызывать из другого потока, пока идёт svet_screen_start.
 * Кадры берутся из общей памяти (без DMA-BUF) и уменьшаются на процессоре в пиксели 0x00RRGGBB.
 */
#include <errno.h>
#include <pthread.h>
#include <stdatomic.h>
#include <stdint.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <unistd.h>

#include <gio/gio.h>
#include <gio/gunixfdlist.h>
#include <pipewire/pipewire.h>
#include <spa/param/buffers.h>
#include <spa/param/video/format-utils.h>

#define PORTAL_NAME "org.freedesktop.portal.Desktop"
#define PORTAL_PATH "/org/freedesktop/portal/desktop"
#define SCREENCAST_INTERFACE "org.freedesktop.portal.ScreenCast"
#define REQUEST_INTERFACE "org.freedesktop.portal.Request"
#define SESSION_INTERFACE "org.freedesktop.portal.Session"

/* результат svet_screen_start */
#define SVET_OK 0
#define SVET_CANCELLED 1
#define SVET_FAILED 2

/* наибольшее число отсчётов по одной стороне блока при уменьшении */
#define SAMPLES_PER_SIDE 4
#define DBUS_TIMEOUT_MILLIS 5000
#define FIRST_FRAME_TIMEOUT_MILLIS 1000

typedef struct {
    GMainContext *context;
    GDBusConnection *bus;
    char *session;
    guint closed_subscription;
    atomic_int cancelled;
    atomic_int lost;

    struct pw_thread_loop *loop;
    struct pw_context *pw_context;
    struct pw_core *core;
    struct pw_stream *stream;
    struct spa_hook core_listener;
    struct spa_hook stream_listener;

    /* формат потока, меняется только в потоке PipeWire */
    int source_width;
    int source_height;
    int swap_red_blue;

    /* размер кадра, после старта не меняется */
    int width;
    int height;
    int *columns; /* width * SAMPLES_PER_SIDE смещений по x */
    int *rows;    /* height * SAMPLES_PER_SIDE номеров строк */

    pthread_mutex_t mutex;
    uint32_t *frame;   /* готовый кадр, под mutex */
    uint32_t *scratch; /* кадр в работе */
    int fresh;         /* под mutex */
    atomic_int frames;
} Capture;

static pthread_once_t pipewire_once = PTHREAD_ONCE_INIT;

static void init_pipewire(void) {
    pw_init(NULL, NULL);
}

static void set_error(char *error, int capacity, const char *message) {
    if (error != NULL && capacity > 0) snprintf(error, (size_t) capacity, "%s", message);
}

/* ---------- уменьшение кадра ---------- */

/* таблицы координат отсчётов: по SAMPLES_PER_SIDE точек, равномерно внутри блока исходных пикселей */
static void fill_samples(int *samples, int target, int source) {
    for (int i = 0; i < target; i++) {
        double start = (double) i * source / target;
        double step = (double) source / target / SAMPLES_PER_SIDE;
        for (int s = 0; s < SAMPLES_PER_SIDE; s++) {
            int position = (int) (start + (s + 0.5) * step);
            samples[i * SAMPLES_PER_SIDE + s] = position < source ? position : source - 1;
        }
    }
}

static void downscale(Capture *capture, const uint8_t *data, int stride) {
    const int count = SAMPLES_PER_SIDE * SAMPLES_PER_SIDE;
    for (int y = 0; y < capture->height; y++) {
        const int *rows = capture->rows + y * SAMPLES_PER_SIDE;
        uint32_t *target = capture->scratch + (size_t) y * capture->width;
        for (int x = 0; x < capture->width; x++) {
            const int *columns = capture->columns + x * SAMPLES_PER_SIDE;
            unsigned first = 0, green = 0, third = 0;
            for (int i = 0; i < SAMPLES_PER_SIDE; i++) {
                const uint8_t *line = data + (size_t) rows[i] * stride;
                for (int j = 0; j < SAMPLES_PER_SIDE; j++) {
                    const uint8_t *pixel = line + (size_t) columns[j] * 4;
                    first += pixel[0];
                    green += pixel[1];
                    third += pixel[2];
                }
            }
            unsigned red = capture->swap_red_blue ? first : third;
            unsigned blue = capture->swap_red_blue ? third : first;
            target[x] = (red / count) << 16 | (green / count) << 8 | (blue / count);
        }
    }
}

/* ---------- PipeWire ---------- */

static void on_process(void *userdata) {
    Capture *capture = userdata;
    struct pw_buffer *latest = NULL;
    struct pw_buffer *next;
    /* нужен только самый новый буфер, остальные сразу возвращаются */
    while ((next = pw_stream_dequeue_buffer(capture->stream)) != NULL) {
        if (latest != NULL) pw_stream_queue_buffer(capture->stream, latest);
        latest = next;
    }
    if (latest == NULL) return;

    struct spa_data *data = &latest->buffer->datas[0];
    struct spa_chunk *chunk = data->chunk;
    if (data->data != NULL && capture->source_width > 0 && chunk->size > 0
        && !(chunk->flags & SPA_CHUNK_FLAG_CORRUPTED)) {
        int stride = chunk->stride > 0 ? chunk->stride : capture->source_width * 4;
        uint64_t end = (uint64_t) chunk->offset + (uint64_t) stride * (capture->source_height - 1)
                       + (uint64_t) capture->source_width * 4;
        if (end <= data->maxsize) {
            downscale(capture, (const uint8_t *) data->data + chunk->offset, stride);
            pthread_mutex_lock(&capture->mutex);
            memcpy(capture->frame, capture->scratch, sizeof(uint32_t) * (size_t) capture->width * capture->height);
            capture->fresh = 1;
            pthread_mutex_unlock(&capture->mutex);
            if (atomic_fetch_add(&capture->frames, 1) == 0) pw_thread_loop_signal(capture->loop, false);
        }
    }
    pw_stream_queue_buffer(capture->stream, latest);
}

static int allocate_frame(Capture *capture, int source_width, int source_height) {
    if (capture->frame != NULL) return 0;
    if (capture->width > source_width) capture->width = source_width;
    if (capture->height <= 0) {
        /* высота по пропорциям экрана с округлением */
        capture->height = (capture->width * source_height + source_width / 2) / source_width;
        if (capture->height < 1) capture->height = 1;
    }
    size_t pixels = (size_t) capture->width * capture->height;
    capture->columns = malloc(sizeof(int) * (size_t) capture->width * SAMPLES_PER_SIDE);
    capture->rows = malloc(sizeof(int) * (size_t) capture->height * SAMPLES_PER_SIDE);
    capture->scratch = calloc(pixels, sizeof(uint32_t));
    capture->frame = calloc(pixels, sizeof(uint32_t));
    return capture->columns && capture->rows && capture->scratch && capture->frame ? 0 : -1;
}

static void on_param_changed(void *userdata, uint32_t id, const struct spa_pod *param) {
    Capture *capture = userdata;
    if (param == NULL || id != SPA_PARAM_Format) return;

    struct spa_video_info_raw info;
    memset(&info, 0, sizeof(info));
    if (spa_format_video_raw_parse(param, &info) < 0 || info.size.width == 0 || info.size.height == 0
        || allocate_frame(capture, (int) info.size.width, (int) info.size.height) != 0) {
        atomic_store(&capture->lost, 1);
        pw_thread_loop_signal(capture->loop, false);
        return;
    }
    /* разрешение монитора могло измениться: размер кадра прежний, отсчёты пересчитываются */
    capture->source_width = (int) info.size.width;
    capture->source_height = (int) info.size.height;
    capture->swap_red_blue = info.format == SPA_VIDEO_FORMAT_RGBx || info.format == SPA_VIDEO_FORMAT_RGBA;
    fill_samples(capture->columns, capture->width, capture->source_width);
    fill_samples(capture->rows, capture->height, capture->source_height);

    /* только общая память: DMA-BUF потребовал бы OpenGL или Vulkan */
    uint8_t buffer[256];
    struct spa_pod_builder builder = SPA_POD_BUILDER_INIT(buffer, sizeof(buffer));
    const struct spa_pod *params[1];
    params[0] = spa_pod_builder_add_object(&builder,
        SPA_TYPE_OBJECT_ParamBuffers, SPA_PARAM_Buffers,
        SPA_PARAM_BUFFERS_dataType, SPA_POD_CHOICE_FLAGS_Int((1 << SPA_DATA_MemPtr) | (1 << SPA_DATA_MemFd)));
    pw_stream_update_params(capture->stream, params, 1);
    pw_thread_loop_signal(capture->loop, false);
}

static void on_state_changed(void *userdata, enum pw_stream_state old, enum pw_stream_state state,
                             const char *error) {
    Capture *capture = userdata;
    (void) error;
    if (state == PW_STREAM_STATE_ERROR
        || (state == PW_STREAM_STATE_UNCONNECTED && old != PW_STREAM_STATE_UNCONNECTED)) {
        atomic_store(&capture->lost, 1);
        pw_thread_loop_signal(capture->loop, false);
    }
}

static void on_core_error(void *userdata, uint32_t id, int seq, int res, const char *message) {
    Capture *capture = userdata;
    (void) seq;
    (void) res;
    (void) message;
    if (id == PW_ID_CORE) {
        atomic_store(&capture->lost, 1);
        pw_thread_loop_signal(capture->loop, false);
    }
}

static const struct pw_stream_events stream_events = {
    PW_VERSION_STREAM_EVENTS,
    .state_changed = on_state_changed,
    .param_changed = on_param_changed,
    .process = on_process,
};

static const struct pw_core_events core_events = {
    PW_VERSION_CORE_EVENTS,
    .error = on_core_error,
};

/* подключается к узлу портала; fd переходит во владение PipeWire */
static int connect_stream(Capture *capture, int fd, uint32_t node, int fps, char *error, int error_capacity) {
    capture->loop = pw_thread_loop_new("svet-screen", NULL);
    if (capture->loop != NULL) {
        capture->pw_context = pw_context_new(pw_thread_loop_get_loop(capture->loop), NULL, 0);
    }
    if (capture->pw_context == NULL || pw_thread_loop_start(capture->loop) < 0) {
        close(fd);
        set_error(error, error_capacity, "PipeWire is not available");
        return SVET_FAILED;
    }

    int status = SVET_FAILED;
    pw_thread_loop_lock(capture->loop);
    capture->core = pw_context_connect_fd(capture->pw_context, fd, NULL, 0);
    if (capture->core == NULL) {
        set_error(error, error_capacity, "Cannot connect to PipeWire");
        goto done;
    }
    pw_core_add_listener(capture->core, &capture->core_listener, &core_events, capture);
    capture->stream = pw_stream_new(capture->core, "ambi-svet", pw_properties_new(
        PW_KEY_MEDIA_TYPE, "Video",
        PW_KEY_MEDIA_CATEGORY, "Capture",
        PW_KEY_MEDIA_ROLE, "Screen",
        NULL));
    if (capture->stream == NULL) {
        set_error(error, error_capacity, "Cannot create PipeWire stream");
        goto done;
    }
    pw_stream_add_listener(capture->stream, &capture->stream_listener, &stream_events, capture);

    uint8_t buffer[1024];
    struct spa_pod_builder builder = SPA_POD_BUILDER_INIT(buffer, sizeof(buffer));
    const struct spa_pod *params[1];
    params[0] = spa_pod_builder_add_object(&builder,
        SPA_TYPE_OBJECT_Format, SPA_PARAM_EnumFormat,
        SPA_FORMAT_mediaType, SPA_POD_Id(SPA_MEDIA_TYPE_video),
        SPA_FORMAT_mediaSubtype, SPA_POD_Id(SPA_MEDIA_SUBTYPE_raw),
        SPA_FORMAT_VIDEO_format, SPA_POD_CHOICE_ENUM_Id(5,
            SPA_VIDEO_FORMAT_BGRx,
            SPA_VIDEO_FORMAT_BGRx, SPA_VIDEO_FORMAT_BGRA, SPA_VIDEO_FORMAT_RGBx, SPA_VIDEO_FORMAT_RGBA),
        SPA_FORMAT_VIDEO_size, SPA_POD_CHOICE_RANGE_Rectangle(
            &SPA_RECTANGLE(1920, 1080), &SPA_RECTANGLE(1, 1), &SPA_RECTANGLE(16384, 16384)),
        /* предпочтительно 0/1 (кадры по мере изменения экрана), но подходит и постоянная частота */
        SPA_FORMAT_VIDEO_framerate, SPA_POD_CHOICE_RANGE_Fraction(
            &SPA_FRACTION(0, 1), &SPA_FRACTION(0, 1), &SPA_FRACTION(1000, 1)),
        SPA_FORMAT_VIDEO_maxFramerate, SPA_POD_CHOICE_RANGE_Fraction(
            &SPA_FRACTION(fps, 1), &SPA_FRACTION(1, 1), &SPA_FRACTION(fps, 1)));

    if (pw_stream_connect(capture->stream, PW_DIRECTION_INPUT, node,
                          PW_STREAM_FLAG_AUTOCONNECT | PW_STREAM_FLAG_MAP_BUFFERS, params, 1) < 0) {
        set_error(error, error_capacity, "Cannot connect PipeWire stream");
        goto done;
    }

    struct timespec deadline;
    pw_thread_loop_get_time(capture->loop, &deadline, DBUS_TIMEOUT_MILLIS * SPA_NSEC_PER_MSEC);
    while (capture->source_width == 0 && !atomic_load(&capture->lost) && !atomic_load(&capture->cancelled)) {
        if (pw_thread_loop_timed_wait_full(capture->loop, &deadline) != 0) break;
    }
    if (capture->source_width == 0 || atomic_load(&capture->lost)) {
        set_error(error, error_capacity, "PipeWire stream did not start");
        goto done;
    }
    /* первый кадр желателен, но не обязателен: при неподвижном экране он может прийти позже */
    pw_thread_loop_get_time(capture->loop, &deadline, FIRST_FRAME_TIMEOUT_MILLIS * SPA_NSEC_PER_MSEC);
    while (atomic_load(&capture->frames) == 0 && !atomic_load(&capture->lost)) {
        if (pw_thread_loop_timed_wait_full(capture->loop, &deadline) != 0) break;
    }
    status = SVET_OK;
done:
    pw_thread_loop_unlock(capture->loop);
    return status;
}

/* ---------- XDG Desktop Portal ---------- */

typedef struct {
    int done;
    uint32_t code;
    GVariant *results;
} Response;

static void on_response(GDBusConnection *bus, const gchar *sender, const gchar *path, const gchar *interface,
                        const gchar *signal, GVariant *parameters, gpointer userdata) {
    (void) bus;
    (void) sender;
    (void) path;
    (void) interface;
    (void) signal;
    Response *response = userdata;
    if (response->done) return;
    g_variant_get(parameters, "(u@a{sv})", &response->code, &response->results);
    response->done = 1;
}

static void on_session_closed(GDBusConnection *bus, const gchar *sender, const gchar *path, const gchar *interface,
                              const gchar *signal, GVariant *parameters, gpointer userdata) {
    (void) bus;
    (void) sender;
    (void) path;
    (void) interface;
    (void) signal;
    (void) parameters;
    atomic_store(&((Capture *) userdata)->lost, 1);
}

/* имя отправителя в виде, принятом в путях объектов портала */
static char *sender_path_element(GDBusConnection *bus) {
    char *sender = g_strdup(g_dbus_connection_get_unique_name(bus) + 1);
    g_strdelimit(sender, ".", '_');
    return sender;
}

/*
 * Вызывает метод портала и ждёт сигнал Response. Забирает builder с опциями.
 * arguments - аргументы перед опциями: путь сессии и/или окно-родитель.
 */
static int portal_request(Capture *capture, const char *method, const char *session, const char *parent,
                          GVariantBuilder *options, gint64 deadline, GVariant **results,
                          char *error, int error_capacity) {
    static atomic_int counter;
    char token[48];
    snprintf(token, sizeof(token), "svet%d_%d", (int) getpid(), atomic_fetch_add(&counter, 1));
    g_variant_builder_add(options, "{sv}", "handle_token", g_variant_new_string(token));

    char *sender = sender_path_element(capture->bus);
    char *request = g_strdup_printf(PORTAL_PATH "/request/%s/%s", sender, token);
    g_free(sender);

    /* подписка до вызова, чтобы не пропустить быстрый ответ */
    Response response = {0, 0, NULL};
    guint subscription = g_dbus_connection_signal_subscribe(capture->bus, PORTAL_NAME, REQUEST_INTERFACE,
        "Response", request, NULL, G_DBUS_SIGNAL_FLAGS_NO_MATCH_RULE, on_response, &response, NULL);
    char *match = g_strdup_printf("type='signal',interface='" REQUEST_INTERFACE "',path='%s'", request);
    GVariant *matched = g_dbus_connection_call_sync(capture->bus, "org.freedesktop.DBus", "/org/freedesktop/DBus",
        "org.freedesktop.DBus", "AddMatch", g_variant_new("(s)", match), NULL,
        G_DBUS_CALL_FLAGS_NONE, DBUS_TIMEOUT_MILLIS, NULL, NULL);
    if (matched != NULL) g_variant_unref(matched);

    GVariantBuilder arguments;
    g_variant_builder_init(&arguments, G_VARIANT_TYPE_TUPLE);
    if (session != NULL) g_variant_builder_add(&arguments, "o", session);
    if (parent != NULL) g_variant_builder_add(&arguments, "s", parent);
    g_variant_builder_add_value(&arguments, g_variant_builder_end(options));

    int status = SVET_FAILED;
    GError *failure = NULL;
    GVariant *reply = g_dbus_connection_call_sync(capture->bus, PORTAL_NAME, PORTAL_PATH, SCREENCAST_INTERFACE,
        method, g_variant_builder_end(&arguments), NULL, G_DBUS_CALL_FLAGS_NONE, DBUS_TIMEOUT_MILLIS,
        NULL, &failure);
    if (reply == NULL) {
        char *message = g_strdup_printf("Portal %s failed: %s", method, failure->message);
        set_error(error, error_capacity, message);
        g_free(message);
        g_error_free(failure);
    } else {
        g_variant_unref(reply);
        while (!response.done && !atomic_load(&capture->cancelled) && g_get_monotonic_time() < deadline) {
            if (!g_main_context_iteration(capture->context, FALSE)) g_usleep(10000);
        }
        if (!response.done) {
            /* закрыть диалог, если он ещё открыт */
            GVariant *closed = g_dbus_connection_call_sync(capture->bus, PORTAL_NAME, request, REQUEST_INTERFACE,
                "Close", NULL, NULL, G_DBUS_CALL_FLAGS_NONE, DBUS_TIMEOUT_MILLIS, NULL, NULL);
            if (closed != NULL) g_variant_unref(closed);
            set_error(error, error_capacity, atomic_load(&capture->cancelled)
                ? "Screen capture start cancelled" : "Portal did not answer in time");
        } else if (response.code == 0) {
            status = SVET_OK;
            if (results != NULL) *results = g_variant_ref(response.results);
        } else if (response.code == 1) {
            status = SVET_CANCELLED;
            set_error(error, error_capacity, "Screen sharing was cancelled by the user");
        } else {
            char *message = g_strdup_printf("Portal %s was rejected", method);
            set_error(error, error_capacity, message);
            g_free(message);
        }
    }

    g_dbus_connection_signal_unsubscribe(capture->bus, subscription);
    GVariant *removed = g_dbus_connection_call_sync(capture->bus, "org.freedesktop.DBus", "/org/freedesktop/DBus",
        "org.freedesktop.DBus", "RemoveMatch", g_variant_new("(s)", match), NULL,
        G_DBUS_CALL_FLAGS_NONE, DBUS_TIMEOUT_MILLIS, NULL, NULL);
    if (removed != NULL) g_variant_unref(removed);
    /* обработчики, поставленные в очередь до отписки, отрабатывают, пока response ещё жив */
    while (g_main_context_iteration(capture->context, FALSE)) {}
    if (response.results != NULL) g_variant_unref(response.results);
    g_free(match);
    g_free(request);
    return status;
}

/* открывает сессию ScreenCast и возвращает дескриптор PipeWire и номер узла с кадрами монитора */
static int open_portal(Capture *capture, const char *restore_token, int timeout_millis,
                       char *new_token, int token_capacity, int *fd, uint32_t *node,
                       char *error, int error_capacity) {
    GError *failure = NULL;
    capture->bus = g_bus_get_sync(G_BUS_TYPE_SESSION, NULL, &failure);
    if (capture->bus == NULL) {
        set_error(error, error_capacity, failure->message);
        g_error_free(failure);
        return SVET_FAILED;
    }
    /* общее соединение по умолчанию завершает процесс при обрыве */
    g_dbus_connection_set_exit_on_close(capture->bus, FALSE);

    gint64 deadline = g_get_monotonic_time() + (gint64) timeout_millis * 1000;
    GVariantBuilder options;
    GVariant *results = NULL;

    char session_token[32];
    static atomic_int counter;
    snprintf(session_token, sizeof(session_token), "svet%d_%d", (int) getpid(), atomic_fetch_add(&counter, 1));
    g_variant_builder_init(&options, G_VARIANT_TYPE_VARDICT);
    g_variant_builder_add(&options, "{sv}", "session_handle_token", g_variant_new_string(session_token));
    int status = portal_request(capture, "CreateSession", NULL, NULL, &options, deadline, &results,
                                error, error_capacity);
    if (status != SVET_OK) return status;

    const char *session = NULL;
    if (!g_variant_lookup(results, "session_handle", "&s", &session)) {
        g_variant_unref(results);
        set_error(error, error_capacity, "Portal returned no session");
        return SVET_FAILED;
    }
    capture->session = g_strdup(session);
    g_variant_unref(results);
    capture->closed_subscription = g_dbus_connection_signal_subscribe(capture->bus, PORTAL_NAME,
        SESSION_INTERFACE, "Closed", capture->session, NULL, G_DBUS_SIGNAL_FLAGS_NONE,
        on_session_closed, capture, NULL);

    g_variant_builder_init(&options, G_VARIANT_TYPE_VARDICT);
    g_variant_builder_add(&options, "{sv}", "types", g_variant_new_uint32(1)); /* только мониторы */
    g_variant_builder_add(&options, "{sv}", "multiple", g_variant_new_boolean(FALSE));
    g_variant_builder_add(&options, "{sv}", "persist_mode", g_variant_new_uint32(2)); /* до отзыва */
    if (restore_token != NULL && restore_token[0] != '\0') {
        g_variant_builder_add(&options, "{sv}", "restore_token", g_variant_new_string(restore_token));
    }
    status = portal_request(capture, "SelectSources", capture->session, NULL, &options, deadline, NULL,
                            error, error_capacity);
    if (status != SVET_OK) return status;

    g_variant_builder_init(&options, G_VARIANT_TYPE_VARDICT);
    results = NULL;
    status = portal_request(capture, "Start", capture->session, "", &options, deadline, &results,
                            error, error_capacity);
    if (status != SVET_OK) return status;

    const char *token = NULL;
    if (g_variant_lookup(results, "restore_token", "&s", &token) && (int) strlen(token) < token_capacity) {
        strcpy(new_token, token);
    }
    GVariant *streams = g_variant_lookup_value(results, "streams", G_VARIANT_TYPE("a(ua{sv})"));
    if (streams == NULL || g_variant_n_children(streams) == 0) {
        if (streams != NULL) g_variant_unref(streams);
        g_variant_unref(results);
        set_error(error, error_capacity, "Portal returned no streams");
        return SVET_FAILED;
    }
    g_variant_get_child(streams, 0, "(u@a{sv})", node, NULL);
    g_variant_unref(streams);
    g_variant_unref(results);

    g_variant_builder_init(&options, G_VARIANT_TYPE_VARDICT);
    GUnixFDList *descriptors = NULL;
    GVariant *reply = g_dbus_connection_call_with_unix_fd_list_sync(capture->bus, PORTAL_NAME, PORTAL_PATH,
        SCREENCAST_INTERFACE, "OpenPipeWireRemote",
        g_variant_new("(oa{sv})", capture->session, &options), G_VARIANT_TYPE("(h)"),
        G_DBUS_CALL_FLAGS_NONE, DBUS_TIMEOUT_MILLIS, NULL, &descriptors, NULL, &failure);
    if (reply == NULL) {
        set_error(error, error_capacity, failure->message);
        g_error_free(failure);
        return SVET_FAILED;
    }
    gint32 index = 0;
    g_variant_get(reply, "(h)", &index);
    g_variant_unref(reply);
    *fd = descriptors != NULL ? g_unix_fd_list_get(descriptors, index, NULL) : -1;
    if (descriptors != NULL) g_object_unref(descriptors);
    if (*fd < 0) {
        set_error(error, error_capacity, "Portal returned no PipeWire descriptor");
        return SVET_FAILED;
    }
    return SVET_OK;
}

/* ---------- интерфейс для JVM ---------- */

void *svet_screen_create(void) {
    pthread_once(&pipewire_once, init_pipewire);
    Capture *capture = calloc(1, sizeof(Capture));
    if (capture == NULL) return NULL;
    pthread_mutex_init(&capture->mutex, NULL);
    capture->context = g_main_context_new();
    return capture;
}

/*
 * Запускает захват; вызывается один раз.
 * size: на входе желаемые ширина и высота кадра (высота 0 - по пропорциям экрана), на выходе фактические.
 * new_token: буфер под новый токен восстановления, остаётся пустым, если портал его не выдал.
 */
int svet_screen_start(void *handle, int *size, int fps, const char *restore_token, int timeout_millis,
                      char *new_token, int token_capacity, char *error, int error_capacity) {
    Capture *capture = handle;
    if (token_capacity > 0) new_token[0] = '\0';
    capture->width = size[0];
    capture->height = size[1];
    if (capture->width < 1) {
        set_error(error, error_capacity, "Invalid frame width");
        return SVET_FAILED;
    }

    int fd = -1;
    uint32_t node = 0;
    g_main_context_push_thread_default(capture->context);
    int status = open_portal(capture, restore_token, timeout_millis, new_token, token_capacity, &fd, &node,
                             error, error_capacity);
    g_main_context_pop_thread_default(capture->context);
    if (status != SVET_OK) return status;

    status = connect_stream(capture, fd, node, fps > 0 ? fps : 30, error, error_capacity);
    size[0] = capture->width;
    size[1] = capture->height;
    return status;
}

void svet_screen_cancel(void *handle) {
    atomic_store(&((Capture *) handle)->cancelled, 1);
}

/* 1 - скопирован новый кадр, 0 - нового нет, -1 - захват потерян */
int svet_screen_copy_frame(void *handle, uint32_t *target, int capacity) {
    Capture *capture = handle;
    /* доставляет сигнал о закрытии сессии */
    while (g_main_context_iteration(capture->context, FALSE)) {}
    if (atomic_load(&capture->lost) || capture->frame == NULL) return -1;
    if (capacity < capture->width * capture->height) return -1;

    int fresh;
    pthread_mutex_lock(&capture->mutex);
    fresh = capture->fresh;
    if (fresh) {
        memcpy(target, capture->frame, sizeof(uint32_t) * (size_t) capture->width * capture->height);
        capture->fresh = 0;
    }
    pthread_mutex_unlock(&capture->mutex);
    return fresh;
}

void svet_screen_destroy(void *handle) {
    Capture *capture = handle;
    if (capture->loop != NULL) pw_thread_loop_stop(capture->loop);
    if (capture->stream != NULL) pw_stream_destroy(capture->stream);
    if (capture->core != NULL) pw_core_disconnect(capture->core);
    if (capture->pw_context != NULL) pw_context_destroy(capture->pw_context);
    if (capture->loop != NULL) pw_thread_loop_destroy(capture->loop);

    if (capture->bus != NULL) {
        if (capture->session != NULL) {
            g_dbus_connection_signal_unsubscribe(capture->bus, capture->closed_subscription);
            GVariant *closed = g_dbus_connection_call_sync(capture->bus, PORTAL_NAME, capture->session,
                SESSION_INTERFACE, "Close", NULL, NULL, G_DBUS_CALL_FLAGS_NONE, DBUS_TIMEOUT_MILLIS, NULL, NULL);
            if (closed != NULL) g_variant_unref(closed);
        }
        g_object_unref(capture->bus);
    }
    while (g_main_context_iteration(capture->context, FALSE)) {}
    g_main_context_unref(capture->context);
    pthread_mutex_destroy(&capture->mutex);
    g_free(capture->session);
    free(capture->columns);
    free(capture->rows);
    free(capture->scratch);
    free(capture->frame);
    free(capture);
}
