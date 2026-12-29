package com.evms.Ev.managment.System.warranty;

import java.io.IOException;
import java.nio.file.Files;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.concurrent.TimeUnit;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;
import static com.evms.Ev.managment.System.warranty.ClaimController.*;
import static org.springframework.http.HttpStatus.*;

@RestController
class ClaimEvidenceController {
    private static final String FILE = "/{id}/documents/content";
    private static final String HASH = "[a-f0-9]{64}";
    private final Claims claims;
    private final String scanner;

    ClaimEvidenceController(Claims claims,@Value("${EVMS_EVIDENCE_SCANNER:}") String scanner) {
        this.claims=claims;
        this.scanner=scanner;
    }

    @PostMapping(path={C+FILE,V+FILE,A+FILE}, consumes=MediaType.MULTIPART_FORM_DATA_VALUE)
    Object upload(@AuthenticationPrincipal Jwt jwt,@PathVariable long id,@RequestParam long version,
                  @RequestParam @Pattern(regexp="[A-Z_]{1,40}") String kind,
                  @RequestParam MultipartFile file) throws IOException, NoSuchAlgorithmException {
        claims.checkEvidenceUpload(jwt,id,version);
        String name=file.getOriginalFilename();
        if (name==null || !name.matches("[a-zA-Z0-9_-]{1,130}\\.(jpg|jpeg|png|pdf|mp4)"))
            throw new ResponseStatusException(BAD_REQUEST,"Invalid evidence filename");
        String extension=name.substring(name.lastIndexOf('.')+1);
        if (file.isEmpty() || file.getSize()>1048576L*(extension.equals("mp4")?50:10))
            throw new ResponseStatusException(PAYLOAD_TOO_LARGE,"Evidence exceeds the file size limit");
        byte[] bytes=file.getBytes();
        String mime=switch(extension) {
            case "jpg","jpeg" -> matches(bytes,0,"ffd8ff")?"image/jpeg":null;
            case "png" -> matches(bytes,0,"89504e470d0a1a0a")?"image/png":null;
            case "pdf" -> matches(bytes,0,"255044462d")?"application/pdf":null;
            case "mp4" -> bytes.length>=16 && matches(bytes,4,"66747970")?"video/mp4":null;
            default -> null;
        };
        if (mime==null || !mime.equals(file.getContentType()))
            throw new ResponseStatusException(UNSUPPORTED_MEDIA_TYPE,"Evidence type does not match its content");
        scan(bytes);
        String hash=HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
        return claims.document(jwt,id,new Claims.Evidence(version,kind,name,mime,bytes.length,hash),bytes);
    }

    private static boolean matches(byte[] content,int offset,String hex) {
        byte[] signature=HexFormat.of().parseHex(hex);
        if (content.length<offset+signature.length) return false;
        for (int i=0;i<signature.length;i++) if (content[offset+i]!=signature[i]) return false;
        return true;
    }

    private void scan(byte[] content) throws IOException {
        if (scanner.isBlank()) throw new ResponseStatusException(SERVICE_UNAVAILABLE,"Evidence scanner is unavailable");
        var path=Files.createTempFile("evms-evidence-", ".upload");
        Process process=null;
        try {
            Files.write(path,content);
            process=new ProcessBuilder(scanner,"--no-summary",path.toString())
                    .redirectOutput(ProcessBuilder.Redirect.DISCARD)
                    .redirectError(ProcessBuilder.Redirect.DISCARD).start();
            if (!process.waitFor(30,TimeUnit.SECONDS))
                throw new ResponseStatusException(SERVICE_UNAVAILABLE,"Evidence scan timed out");
            if (process.exitValue()==1) throw new ResponseStatusException(UNPROCESSABLE_ENTITY,"Evidence rejected by scanner");
            if (process.exitValue()!=0) throw new ResponseStatusException(SERVICE_UNAVAILABLE,"Evidence scan failed");
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new ResponseStatusException(SERVICE_UNAVAILABLE,"Evidence scan interrupted");
        } catch (IOException ex) {
            throw new ResponseStatusException(SERVICE_UNAVAILABLE,"Evidence scanner is unavailable");
        } finally {
            if (process!=null && process.isAlive()) process.destroyForcibly();
            Files.deleteIfExists(path);
        }
    }

    @GetMapping({C+FILE+"/{hash}",V+FILE+"/{hash}",A+FILE+"/{hash}"})
    ResponseEntity<byte[]> download(@AuthenticationPrincipal Jwt jwt,@PathVariable long id,
                                    @PathVariable @Pattern(regexp=HASH) String hash) {
        var evidence=claims.downloadEvidence(jwt,id,hash);
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .contentType(MediaType.APPLICATION_OCTET_STREAM)
                .header("X-Content-Type-Options","nosniff")
                .header(HttpHeaders.CONTENT_DISPOSITION,ContentDisposition.attachment().filename(evidence.fileName()).build().toString())
                .body(evidence.content());
    }

    @DeleteMapping(A+FILE+"/{hash}")
    @ResponseStatus(NO_CONTENT)
    void purge(@AuthenticationPrincipal Jwt jwt,@PathVariable long id,@PathVariable @Pattern(regexp=HASH) String hash,
               @RequestParam long version,@RequestParam @NotBlank @Size(max=500) String reason) {
        claims.purgeEvidence(jwt,id,hash,version,reason);
    }
}
