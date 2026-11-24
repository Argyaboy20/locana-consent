package com.locana.controller;

import com.locana.entity.User;
import com.locana.repository.ConsentGrantRepository;
import com.locana.repository.ConsentRequestRepository;
import com.locana.repository.LocationPointRepository;
import com.locana.repository.UserRepository;
import com.locana.security.JwtTokenProvider;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.Base64;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Pattern;

@RestController
@RequestMapping("/api/account")
public class AccountController {

    private static final Pattern USERNAME_RE = Pattern.compile("^[A-Za-z0-9_]{3,30}$");
    private static final Pattern EMAIL_RE = Pattern.compile("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$");
    private static final String AVATAR_PREFIX = "data:image/jpeg;base64,";
    private static final int MAX_AVATAR_CHARS = 120_000;

    private final UserRepository userRepository;
    private final ConsentGrantRepository grantRepository;
    private final ConsentRequestRepository requestRepository;
    private final LocationPointRepository locationRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtTokenProvider tokenProvider;

    public AccountController(UserRepository userRepository,
                             ConsentGrantRepository grantRepository,
                             ConsentRequestRepository requestRepository,
                             LocationPointRepository locationRepository,
                             PasswordEncoder passwordEncoder,
                             JwtTokenProvider tokenProvider) {
        this.userRepository = userRepository;
        this.grantRepository = grantRepository;
        this.requestRepository = requestRepository;
        this.locationRepository = locationRepository;
        this.passwordEncoder = passwordEncoder;
        this.tokenProvider = tokenProvider;
    }

    public record MeView(UUID id, String username, String email, Instant createdAt, String avatar) {}
    public record ProfileUpdate(String username, String email, String currentPassword, String newPassword) {}
    public record AvatarBody(String avatar) {}
    public record DeleteRequest(String confirmUsername) {}

    private static ResponseStatusException bad(String msg) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, msg);
    }

    private static ResponseStatusException conflict(String msg) {
        return new ResponseStatusException(HttpStatus.CONFLICT, msg);
    }

    private User findUser(UUID userId) {
        return userRepository.findById(userId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Akun tidak ditemukan"));
    }

    /** Pesan error dikirim sebagai JSON {"error": "..."} supaya bisa ditampilkan di halaman. */
    @ExceptionHandler(ResponseStatusException.class)
    public ResponseEntity<Map<String, String>> onError(ResponseStatusException ex) {
        String msg = ex.getReason() == null ? "Terjadi kesalahan" : ex.getReason();
        return ResponseEntity.status(ex.getStatusCode()).body(Map.of("error", msg));
    }

    /** Info akun yang sedang login. */
    @GetMapping("/me")
    public MeView me(@AuthenticationPrincipal UUID userId) {
        User u = findUser(userId);
        return new MeView(u.getId(), u.getUsername(), u.getEmail(), u.getCreatedAt(), u.getAvatar());
    }

    /** Ubah username / email / password. Password saat ini wajib bila email atau password diganti. */
    @PutMapping("/me")
    @Transactional
    public Map<String, String> updateProfile(@AuthenticationPrincipal UUID userId,
                                             @RequestBody ProfileUpdate body) {
        User u = findUser(userId);

        String newUsername = body.username() == null ? u.getUsername() : body.username().trim();
        String newEmail = body.email() == null ? u.getEmail() : body.email().trim();
        String newPassword = body.newPassword() == null ? "" : body.newPassword();

        boolean usernameChanged = !newUsername.equals(u.getUsername());
        boolean emailChanged = !newEmail.equals(u.getEmail());
        boolean passwordChanged = !newPassword.isEmpty();

        if (usernameChanged) {
            if (!USERNAME_RE.matcher(newUsername).matches()) {
                throw bad("Username 3-30 karakter, hanya huruf, angka, dan _");
            }
            if (userRepository.findByUsername(newUsername).isPresent()) {
                throw conflict("Username sudah dipakai");
            }
        }
        if (emailChanged) {
            if (newEmail.length() > 255 || !EMAIL_RE.matcher(newEmail).matches()) {
                throw bad("Format email tidak valid");
            }
            if (userRepository.findByEmail(newEmail).isPresent()) {
                throw conflict("Email sudah dipakai");
            }
        }
        if (passwordChanged && newPassword.length() < 8) {
            throw bad("Password baru minimal 8 karakter");
        }
        if (emailChanged || passwordChanged) {
            String current = body.currentPassword();
            if (current == null || !passwordEncoder.matches(current, u.getPasswordHash())) {
                throw bad("Password saat ini salah");
            }
        }

        if (usernameChanged) u.setUsername(newUsername);
        if (emailChanged) u.setEmail(newEmail);
        if (passwordChanged) u.setPasswordHash(passwordEncoder.encode(newPassword));

        try {
            userRepository.saveAndFlush(u);
        } catch (DataIntegrityViolationException ex) {
            throw conflict("Username atau email sudah dipakai");
        }

        // token membawa username, jadi diterbitkan ulang supaya sesi tidak putus
        return Map.of(
                "token", tokenProvider.generate(u.getId(), u.getUsername()),
                "username", u.getUsername(),
                "email", u.getEmail());
    }

    /** Simpan foto profil (data URL JPEG, sudah dikecilkan di browser). */
    @PutMapping("/avatar")
    public void setAvatar(@AuthenticationPrincipal UUID userId, @RequestBody AvatarBody body) {
        String data = body == null ? null : body.avatar();
        if (data == null || data.length() > MAX_AVATAR_CHARS || !data.startsWith(AVATAR_PREFIX)) {
            throw bad("Foto tidak valid");
        }
        byte[] bytes;
        try {
            bytes = Base64.getDecoder().decode(data.substring(AVATAR_PREFIX.length()));
        } catch (IllegalArgumentException ex) {
            throw bad("Foto tidak valid");
        }
        boolean jpeg = bytes.length > 3
                && (bytes[0] & 0xFF) == 0xFF && (bytes[1] & 0xFF) == 0xD8 && (bytes[2] & 0xFF) == 0xFF;
        if (!jpeg) {
            throw bad("Foto harus berformat JPEG");
        }
        User u = findUser(userId);
        u.setAvatar(data);
        userRepository.save(u);
    }

    @DeleteMapping("/avatar")
    public void deleteAvatar(@AuthenticationPrincipal UUID userId) {
        User u = findUser(userId);
        u.setAvatar(null);
        userRepository.save(u);
    }

    /** Hapus akun permanen: lokasi, izin, permintaan, lalu akunnya. Wajib kirim username sebagai konfirmasi. */
    @DeleteMapping("/me")
    @Transactional
    public void deleteMe(@AuthenticationPrincipal UUID userId, @RequestBody DeleteRequest body) {
        User u = findUser(userId);
        if (body == null || body.confirmUsername() == null
                || !u.getUsername().equals(body.confirmUsername())) {
            throw bad("Konfirmasi username tidak cocok");
        }
        locationRepository.deleteByOwnerId(userId);
        grantRepository.deleteByOwnerId(userId);
        grantRepository.deleteByGranteeId(userId);
        requestRepository.deleteByRequesterId(userId);
        requestRepository.deleteByTargetId(userId);
        userRepository.delete(u);
    }
}