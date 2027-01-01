#include <windows.h>
#include <windowsx.h>
#include <shellapi.h>
#include <stdint.h>
#include <string>
#include <algorithm>

namespace {

constexpr uint32_t kFrameMagic = 0x58414E41; // "XANA"
constexpr uint32_t kFrameVersion = 1;
constexpr uint32_t kMaxWidth = 1920;
constexpr uint32_t kMaxHeight = 1600;
constexpr uint64_t kFrameBytes = 64ull + uint64_t(kMaxWidth) * kMaxHeight * 4ull;
constexpr UINT_PTR kTimer = 1;

struct alignas(8) FrameHeader {
    uint32_t magic;
    uint32_t version;
    volatile LONG64 sequence;
    volatile LONG width;
    volatile LONG height;
    volatile LONG stride;
    volatile LONG status;
    uint8_t reserved[32];
};
static_assert(sizeof(FrameHeader) == 64, "Frame header must remain 64 bytes.");

struct App {
    std::wstring id;
    std::wstring packageName;
    std::wstring component;
    std::wstring title;
    std::wstring basePath;
    std::wstring framePath;
    std::wstring eventsPath;
    std::wstring iconPath;
    HANDLE events = INVALID_HANDLE_VALUE;
    HANDLE frameFile = INVALID_HANDLE_VALUE;
    HANDLE frameMapping = nullptr;
    const uint8_t* frameView = nullptr;
    const FrameHeader* header = nullptr;
    LONG64 lastSequence = -1;
    int lastWidth = 0;
    int lastHeight = 0;
    LONG lastStatus = -1;
    bool mouseDown = false;
    HWND hwnd = nullptr;
    HICON icon = nullptr;
};

std::wstring join(const std::wstring& left, const std::wstring& right) {
    return left + L"\\" + right;
}

void ensureDirectory(const std::wstring& path) {
    if (CreateDirectoryW(path.c_str(), nullptr)) return;
    if (GetLastError() == ERROR_ALREADY_EXISTS) return;
    size_t slash = path.find_last_of(L"\\/");
    if (slash != std::wstring::npos && slash > 2) {
        ensureDirectory(path.substr(0, slash));
        CreateDirectoryW(path.c_str(), nullptr);
    }
}

std::string utf8(const std::wstring& value) {
    if (value.empty()) return {};
    int needed = WideCharToMultiByte(CP_UTF8, WC_ERR_INVALID_CHARS, value.data(),
                                     static_cast<int>(value.size()), nullptr, 0, nullptr, nullptr);
    if (needed <= 0) return {};
    std::string result(static_cast<size_t>(needed), '\0');
    WideCharToMultiByte(CP_UTF8, WC_ERR_INVALID_CHARS, value.data(),
                        static_cast<int>(value.size()), result.data(), needed, nullptr, nullptr);
    return result;
}

std::wstring cleanLabel(std::wstring value) {
    for (wchar_t& ch : value) {
        if (ch == L'\r' || ch == L'\n' || ch == L'\t' || ch == L'|') ch = L' ';
    }
    while (!value.empty() && value.back() == L' ') value.pop_back();
    return value.empty() ? L"Application Android" : value;
}

void appendEvent(App* app, const std::wstring& event) {
    if (!app || app->events == INVALID_HANDLE_VALUE) return;
    std::string line = utf8(event + L"\n");
    if (line.empty()) return;
    DWORD written = 0;
    WriteFile(app->events, line.data(), static_cast<DWORD>(line.size()), &written, nullptr);
}

void closeFrame(App* app) {
    if (app->frameView) UnmapViewOfFile(app->frameView);
    if (app->frameMapping) CloseHandle(app->frameMapping);
    if (app->frameFile != INVALID_HANDLE_VALUE) CloseHandle(app->frameFile);
    app->frameView = nullptr;
    app->header = nullptr;
    app->frameMapping = nullptr;
    app->frameFile = INVALID_HANDLE_VALUE;
    app->lastSequence = -1;
    app->lastWidth = 0;
    app->lastHeight = 0;
    app->lastStatus = -1;
}

bool openFrame(App* app) {
    if (app->frameView) return true;
    HANDLE file = CreateFileW(app->framePath.c_str(), GENERIC_READ,
        FILE_SHARE_READ | FILE_SHARE_WRITE | FILE_SHARE_DELETE, nullptr,
        OPEN_EXISTING, FILE_ATTRIBUTE_NORMAL, nullptr);
    if (file == INVALID_HANDLE_VALUE) return false;

    LARGE_INTEGER size{};
    if (!GetFileSizeEx(file, &size) || size.QuadPart < static_cast<LONGLONG>(kFrameBytes)) {
        CloseHandle(file);
        return false;
    }
    HANDLE mapping = CreateFileMappingW(file, nullptr, PAGE_READONLY, 0,
                                         static_cast<DWORD>(kFrameBytes), nullptr);
    if (!mapping) {
        CloseHandle(file);
        return false;
    }
    const auto* view = static_cast<const uint8_t*>(
        MapViewOfFile(mapping, FILE_MAP_READ, 0, 0, static_cast<SIZE_T>(kFrameBytes)));
    if (!view) {
        CloseHandle(mapping);
        CloseHandle(file);
        return false;
    }
    const auto* header = reinterpret_cast<const FrameHeader*>(view);
    if (header->magic != kFrameMagic || header->version != kFrameVersion) {
        UnmapViewOfFile(view);
        CloseHandle(mapping);
        CloseHandle(file);
        return false;
    }
    app->frameFile = file;
    app->frameMapping = mapping;
    app->frameView = view;
    app->header = header;
    return true;
}

bool frameChanged(App* app) {
    if (!openFrame(app)) return false;
    LONG64 first = InterlockedCompareExchange64(
        const_cast<volatile LONG64*>(&app->header->sequence), 0, 0);
    if (first <= 0 || (first & 1) || first == app->lastSequence) return false;
    LONG width = app->header->width;
    LONG height = app->header->height;
    LONG stride = app->header->stride;
    if (width < 64 || height < 64 || width > static_cast<LONG>(kMaxWidth) ||
        height > static_cast<LONG>(kMaxHeight) || stride < width * 4) return false;
    MemoryBarrier();
    LONG64 second = InterlockedCompareExchange64(
        const_cast<volatile LONG64*>(&app->header->sequence), 0, 0);
    if (first != second || (second & 1)) return false;
    app->lastSequence = second;
    app->lastWidth = width;
    app->lastHeight = height;
    return true;
}

void drawFrame(App* app, HWND hwnd, HDC dc, const RECT& client) {
    if (!app->frameView || !app->header || app->lastWidth <= 0 || app->lastHeight <= 0) {
        SetBkMode(dc, TRANSPARENT);
        SetTextColor(dc, RGB(225, 231, 240));
        RECT text = client;
        LONG status = app->header ? app->header->status : 0;
        const wchar_t* message = status == 4
            ? L"Android n'a pas autorisé l'ouverture de cette application sur son écran virtuel."
            : L"Connexion à l'application Android…";
        DrawTextW(dc, message, -1, &text,
                  DT_CENTER | DT_VCENTER | DT_WORDBREAK);
        return;
    }

    LONG64 before = InterlockedCompareExchange64(
        const_cast<volatile LONG64*>(&app->header->sequence), 0, 0);
    if (before != app->lastSequence || (before & 1)) {
        RECT text = client;
        SetBkMode(dc, TRANSPARENT);
        SetTextColor(dc, RGB(225, 231, 240));
        DrawTextW(dc, L"Actualisation…", -1, &text, DT_CENTER | DT_VCENTER | DT_SINGLELINE);
        return;
    }

    BITMAPINFO info{};
    info.bmiHeader.biSize = sizeof(BITMAPINFOHEADER);
    info.bmiHeader.biWidth = app->lastWidth;
    info.bmiHeader.biHeight = -app->lastHeight; // top-down BGRA
    info.bmiHeader.biPlanes = 1;
    info.bmiHeader.biBitCount = 32;
    info.bmiHeader.biCompression = BI_RGB;
    const void* pixels = app->frameView + 64;
    SetStretchBltMode(dc, HALFTONE);
    StretchDIBits(dc, client.left, client.top,
                  client.right - client.left, client.bottom - client.top,
                  0, 0, app->lastWidth, app->lastHeight, pixels, &info,
                  DIB_RGB_COLORS, SRCCOPY);

    MemoryBarrier();
    LONG64 after = InterlockedCompareExchange64(
        const_cast<volatile LONG64*>(&app->header->sequence), 0, 0);
    if (before != after || (after & 1)) InvalidateRect(hwnd, nullptr, FALSE);

    LONG status = app->header->status;
    if (status == 1 || status == 2 || status == 3 || status == 4) {
        RECT notice = client;
        notice.top = std::max(notice.top, notice.bottom - 34);
        FillRect(dc, &notice, reinterpret_cast<HBRUSH>(GetStockObject(BLACK_BRUSH)));
        SetBkMode(dc, TRANSPARENT);
        SetTextColor(dc, RGB(245, 220, 160));
        const wchar_t* message = status == 1
            ? L"Active « Contrôle tactile XanaOS » dans les paramètres d'accessibilité."
            : status == 2
                ? L"Clavier Android : transfert des touches non disponible dans ce prototype."
                : status == 3
                    ? L"Le flux de l'application Android a rencontré une erreur."
                    : L"Pas de contenu exploitable. Essaie le mode Automatique ou Plein écran.";
        DrawTextW(dc, message, -1, &notice, DT_CENTER | DT_VCENTER | DT_SINGLELINE);
    }
}

void writeRequest(App* app, int width, int height) {
    std::wstring requestPath = join(app->basePath, app->id + L".req");
    std::wstring temporaryPath = requestPath + L".tmp";
    HANDLE file = CreateFileW(temporaryPath.c_str(), GENERIC_WRITE, 0, nullptr,
                              CREATE_ALWAYS, FILE_ATTRIBUTE_NORMAL, nullptr);
    if (file == INVALID_HANDLE_VALUE) return;

    std::wstring payload = app->id + L"\n" + app->packageName + L"\n" +
        app->component + L"\n" + std::to_wstring(width) + L"\n" +
        std::to_wstring(height) + L"\n" + cleanLabel(app->title) + L"\n";
    std::string bytes = utf8(payload);
    DWORD written = 0;
    WriteFile(file, bytes.data(), static_cast<DWORD>(bytes.size()), &written, nullptr);
    FlushFileBuffers(file);
    CloseHandle(file);
    MoveFileExW(temporaryPath.c_str(), requestPath.c_str(),
                MOVEFILE_REPLACE_EXISTING | MOVEFILE_WRITE_THROUGH);
}

LRESULT CALLBACK windowProc(HWND hwnd, UINT message, WPARAM wParam, LPARAM lParam) {
    App* app = reinterpret_cast<App*>(GetWindowLongPtrW(hwnd, GWLP_USERDATA));
    if (message == WM_NCCREATE) {
        auto* create = reinterpret_cast<CREATESTRUCTW*>(lParam);
        app = static_cast<App*>(create->lpCreateParams);
        SetWindowLongPtrW(hwnd, GWLP_USERDATA, reinterpret_cast<LONG_PTR>(app));
    }
    if (!app) return DefWindowProcW(hwnd, message, wParam, lParam);

    switch (message) {
    case WM_CREATE: {
        app->eventsPath = join(app->basePath, app->id + L".events");
        app->framePath = join(app->basePath, app->id + L".frame");
        app->iconPath = join(app->basePath, app->id + L".ico");
        app->hwnd = hwnd;
        app->events = CreateFileW(app->eventsPath.c_str(), FILE_APPEND_DATA,
            FILE_SHARE_READ | FILE_SHARE_WRITE | FILE_SHARE_DELETE, nullptr,
            OPEN_ALWAYS, FILE_ATTRIBUTE_NORMAL, nullptr);
        SetTimer(hwnd, kTimer, 33, nullptr);
        RECT client{};
        GetClientRect(hwnd, &client);
        writeRequest(app, client.right - client.left, client.bottom - client.top);
        return 0;
    }
    case WM_TIMER: {
        if (!app->icon && GetFileAttributesW(app->iconPath.c_str()) != INVALID_FILE_ATTRIBUTES) {
            app->icon = static_cast<HICON>(LoadImageW(nullptr, app->iconPath.c_str(), IMAGE_ICON,
                0, 0, LR_LOADFROMFILE | LR_DEFAULTSIZE));
            if (app->icon) {
                SendMessageW(hwnd, WM_SETICON, ICON_BIG, reinterpret_cast<LPARAM>(app->icon));
                SendMessageW(hwnd, WM_SETICON, ICON_SMALL, reinterpret_cast<LPARAM>(app->icon));
                SetClassLongPtrW(hwnd, GCLP_HICON, reinterpret_cast<LONG_PTR>(app->icon));
                SetClassLongPtrW(hwnd, GCLP_HICONSM, reinterpret_cast<LONG_PTR>(app->icon));
                InvalidateRect(hwnd, nullptr, TRUE);
            }
        }
        bool changed = frameChanged(app);
        // Status 5 means Android opened the app normally on the phone display.
        if (app->header && app->header->status == 5) {
            appendEvent(app, L"C");
            DestroyWindow(hwnd);
            return 0;
        }
        if (app->header && app->header->status != app->lastStatus) {
            app->lastStatus = app->header->status;
            changed = true;
        }
        if (changed) InvalidateRect(hwnd, nullptr, FALSE);
        return 0;
    }
    case WM_SIZE: {
        int width = LOWORD(lParam);
        int height = HIWORD(lParam);
        if (width >= 64 && height >= 64 && wParam != SIZE_MINIMIZED) {
            appendEvent(app, L"R " + std::to_wstring(width) + L" " + std::to_wstring(height));
        }
        return 0;
    }
    case WM_SETFOCUS:
        appendEvent(app, L"F 1");
        return 0;
    case WM_KILLFOCUS:
        appendEvent(app, L"F 0");
        return 0;
    case WM_LBUTTONDOWN:
        app->mouseDown = true;
        SetCapture(hwnd);
        SetFocus(hwnd);
        appendEvent(app, L"D " + std::to_wstring(GET_X_LPARAM(lParam)) + L" " +
                         std::to_wstring(GET_Y_LPARAM(lParam)));
        return 0;
    case WM_MOUSEMOVE:
        if (app->mouseDown) {
            appendEvent(app, L"M " + std::to_wstring(GET_X_LPARAM(lParam)) + L" " +
                             std::to_wstring(GET_Y_LPARAM(lParam)));
        }
        return 0;
    case WM_LBUTTONUP:
        if (app->mouseDown) {
            appendEvent(app, L"U " + std::to_wstring(GET_X_LPARAM(lParam)) + L" " +
                             std::to_wstring(GET_Y_LPARAM(lParam)));
            app->mouseDown = false;
            ReleaseCapture();
        }
        return 0;
    case WM_RBUTTONDOWN:
        appendEvent(app, L"Q " + std::to_wstring(GET_X_LPARAM(lParam)) + L" " +
                         std::to_wstring(GET_Y_LPARAM(lParam)));
        return 0;
    case WM_MOUSEWHEEL: {
        POINT point{GET_X_LPARAM(lParam), GET_Y_LPARAM(lParam)};
        ScreenToClient(hwnd, &point);
        appendEvent(app, L"W " + std::to_wstring(point.x) + L" " +
                         std::to_wstring(point.y) + L" " +
                         std::to_wstring(GET_WHEEL_DELTA_WPARAM(wParam)));
        return 0;
    }
    case WM_KEYDOWN:
        appendEvent(app, L"K " + std::to_wstring(wParam) + L" 1");
        return 0;
    case WM_KEYUP:
        appendEvent(app, L"K " + std::to_wstring(wParam) + L" 0");
        return 0;
    case WM_CHAR:
        appendEvent(app, L"T " + std::to_wstring(static_cast<uint32_t>(wParam)));
        return 0;
    case WM_PAINT: {
        PAINTSTRUCT paint{};
        HDC dc = BeginPaint(hwnd, &paint);
        RECT client{};
        GetClientRect(hwnd, &client);
        drawFrame(app, hwnd, dc, client);
        EndPaint(hwnd, &paint);
        return 0;
    }
    case WM_CLOSE:
        appendEvent(app, L"C");
        DestroyWindow(hwnd);
        return 0;
    case WM_DESTROY:
        KillTimer(hwnd, kTimer);
        app->hwnd = nullptr;
        closeFrame(app);
        if (app->events != INVALID_HANDLE_VALUE) {
            CloseHandle(app->events);
            app->events = INVALID_HANDLE_VALUE;
        }
        if (app->icon) {
            DestroyIcon(app->icon);
            app->icon = nullptr;
        }
        DeleteFileW(app->iconPath.c_str());
        DeleteFileW(app->framePath.c_str());
        DeleteFileW(app->eventsPath.c_str());
        PostQuitMessage(0);
        return 0;
    default:
        return DefWindowProcW(hwnd, message, wParam, lParam);
    }
}

} // namespace

int WINAPI wWinMain(HINSTANCE instance, HINSTANCE, PWSTR, int show) {
    int argc = 0;
    LPWSTR* argv = CommandLineToArgvW(GetCommandLineW(), &argc);
    if (!argv || argc < 4) return 2;

    App app;
    app.packageName = argv[1];
    app.component = argv[2];
    app.title = argc >= 4 ? argv[3] : L"Application Android";
    app.id = std::to_wstring(GetCurrentProcessId()) + L"-" +
             std::to_wstring(GetTickCount64());
    app.basePath = L"C:\\ProgramData\\XanaOS\\windows";
    ensureDirectory(L"C:\\ProgramData");
    ensureDirectory(L"C:\\ProgramData\\XanaOS");
    ensureDirectory(app.basePath);

    WNDCLASSEXW wc{};
    wc.cbSize = sizeof(wc);
    wc.hInstance = instance;
    wc.lpfnWndProc = windowProc;
    wc.lpszClassName = L"XanaOSAndroidWindow";
    wc.hCursor = LoadCursorW(nullptr, IDC_ARROW);
    wc.hIcon = LoadIconW(nullptr, IDI_APPLICATION);
    wc.hbrBackground = reinterpret_cast<HBRUSH>(COLOR_WINDOW + 1);
    if (!RegisterClassExW(&wc) && GetLastError() != ERROR_CLASS_ALREADY_EXISTS) {
        LocalFree(argv);
        return 3;
    }

    RECT rect{0, 0, 1024, 700};
    AdjustWindowRectEx(&rect, WS_OVERLAPPEDWINDOW, FALSE, WS_EX_APPWINDOW);
    HWND window = CreateWindowExW(WS_EX_APPWINDOW, wc.lpszClassName,
        cleanLabel(app.title).c_str(), WS_OVERLAPPEDWINDOW | WS_VISIBLE,
        CW_USEDEFAULT, CW_USEDEFAULT, rect.right - rect.left, rect.bottom - rect.top,
        nullptr, nullptr, instance, &app);
    LocalFree(argv);
    if (!window) return 4;
    ShowWindow(window, show);
    UpdateWindow(window);

    MSG message{};
    while (GetMessageW(&message, nullptr, 0, 0) > 0) {
        TranslateMessage(&message);
        DispatchMessageW(&message);
    }
    return static_cast<int>(message.wParam);
}
