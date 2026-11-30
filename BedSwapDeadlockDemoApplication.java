package com.hospital.beds;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.ReentrantLock;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@SpringBootApplication
public class BedSwapDeadlockDemoApplication {

    public static void main(String[] args) {
        SpringApplication.run(BedSwapDeadlockDemoApplication.class, args);
    }

    public static class Bed {
        public final long id;
        public String currentPatientId;
        public final ReentrantLock lock = new ReentrantLock();

        public Bed(long id, String currentPatientId) {
            this.id = id;
            this.currentPatientId = currentPatientId;
        }
    }

    @Service
    public static class BedSwapService {

        private final Map<Long, Bed> beds = new ConcurrentHashMap<>();

        public BedSwapService() {
            beds.put(1L, new Bed(1L, "PATIENT_A"));
            beds.put(2L, new Bed(2L, "PATIENT_B"));
        }

        // DEADLOCK-PRONE: Locks `fromBed` first, then `toBed`
        public void swapUnsafe(long fromBedId, long toBedId) {
            Bed fromBed = getBed(fromBedId);
            Bed toBed = getBed(toBedId);

            fromBed.lock.lock();
            try {
                sleepQuietly(50);
                toBed.lock.lock();
                try {
                    swapPatients(fromBed, toBed);
                } finally {
                    toBed.lock.unlock();
                }
            } finally {
                fromBed.lock.unlock();
            }
        }

        // FIX 1: Always lock smaller ID first, then larger ID
        public void swapByIdOrder(long bedAId, long bedBId) {
            if (bedAId == bedBId) {
                return;
            }
            Bed bedA = getBed(bedAId);
            Bed bedB = getBed(bedBId);

            Bed first = bedA.id < bedB.id ? bedA : bedB;
            Bed second = bedA.id < bedB.id ? bedB : bedA;

            first.lock.lock();
            try {
                second.lock.lock();
                try {
                    swapPatients(bedA, bedB);
                } finally {
                    second.lock.unlock();
                }
            } finally {
                first.lock.unlock();
            }
        }

        // FIX 2: Use tryLock with a timeout so threads do not hang forever
        public boolean swapWithTimeout(long fromBedId, long toBedId) throws InterruptedException {
            Bed fromBed = getBed(fromBedId);
            Bed toBed = getBed(toBedId);

            if (!fromBed.lock.tryLock(200, TimeUnit.MILLISECONDS)) {
                return false;
            }
            try {
                if (!toBed.lock.tryLock(200, TimeUnit.MILLISECONDS)) {
                    return false;
                }
                try {
                    swapPatients(fromBed, toBed);
                    return true;
                } finally {
                    toBed.lock.unlock();
                }
            } finally {
                fromBed.lock.unlock();
            }
        }

        private void swapPatients(Bed a, Bed b) {
            String temp = a.currentPatientId;
            a.currentPatientId = b.currentPatientId;
            b.currentPatientId = temp;
        }

        private Bed getBed(long id) {
            Bed bed = beds.get(id);
            if (bed == null) {
                throw new IllegalArgumentException("Bed not found: " + id);
            }
            return bed;
        }

        private void sleepQuietly(long millis) {
            try {
                Thread.sleep(millis);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }
    }

    @RestController
    @RequestMapping("/api/beds")
    public static class BedSwapController {

        private final BedSwapService bedSwapService;

        public BedSwapController(BedSwapService bedSwapService) {
            this.bedSwapService = bedSwapService;
        }

        // Trigger deadlock by calling /swap-unsafe/1/2 and /swap-unsafe/2/1 concurrently
        @PostMapping("/swap-unsafe/{fromId}/{toId}")
        public ResponseEntity<String> swapUnsafe(@PathVariable long fromId, @PathVariable long toId) {
            bedSwapService.swapUnsafe(fromId, toId);
            return ResponseEntity.ok("Swapped safely");
        }

        @PostMapping("/swap-ordered/{aId}/{bId}")
        public ResponseEntity<String> swapOrdered(@PathVariable long aId, @PathVariable long bId) {
            bedSwapService.swapByIdOrder(aId, bId);
            return ResponseEntity.ok("Swapped in ID order");
        }

        @PostMapping("/swap-timeout/{fromId}/{toId}")
        public ResponseEntity<String> swapTimeout(@PathVariable long fromId, @PathVariable long toId)
                throws InterruptedException {
            boolean ok = bedSwapService.swapWithTimeout(fromId, toId);
            return ok
                    ? ResponseEntity.ok("Swapped with timeout")
                    : ResponseEntity.status(409).body("Could not acquire locks in time");
        }
    }
}
