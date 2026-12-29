import { z } from "zod";
import { fromBase64url } from "./codes";

const MUSCLES = [
  "CHEST", "LATS", "TRAPS", "DELTS_ANTERIOR", "DELTS_LATERAL", "DELTS_POSTERIOR", "BICEPS", "TRICEPS",
  "FOREARMS", "CORE", "LOWER_BACK", "QUADS", "HAMSTRINGS", "GLUTES", "CALVES",
] as const;

/** Same list as CROWN_EXERCISES in :domain. */
const CROWN_EXERCISES = ["bench_press", "back_squat", "deadlift", "overhead_press", "barbell_row", "pull_up"] as const;

/** No control or invisible formatting characters, which could disguise a name. */
const anyText = (max: number) => z.string().trim().max(max).regex(/^[^\p{Cc}\p{Cf}\p{Zl}\p{Zp}]*$/u);
const visibleText = (max: number) => anyText(max).min(1);
const score = z.number().min(0).max(5);
const timestamp = z.int().positive();
const exerciseId = z.string().regex(/^[A-Za-z0-9_-]{1,64}$/);
const weightKg = z.number().min(0).max(1_000);
const reps = z.int().min(0).max(1_000);
const seconds = z.int().min(0).max(7_200);
const rir = z.int().min(0).max(10);

export const friendCode = z.string().regex(/^IRON-[2-9A-HJ-NP-Z]{4}$/);
export const roomCode = z.string().regex(/^[2-9A-HJ-NP-Z]{6}$/);
export const userId = z.string().regex(/^[A-Za-z0-9_-]{22}$/);
export const sessionId = z.coerce.number().int().positive();

/** Exactly that many characters, and in the only way of writing those bytes. */
const base64url = (length: number) => z.string().length(length).refine((text) => fromBase64url(text) !== null);
const ed25519Key = base64url(43);

export const registration = z.strictObject({ publicKey: ed25519Key, name: visibleText(24) });

/**
 * Ed25519 and ML-DSA-44 keys together. `previous` hands over the account of a key of the first version. Without a name
 * no account is created, only found.
 */
export const hybridRegistration = z.strictObject({
  publicKey: base64url(1_792),
  name: visibleText(24).optional(),
  previous: z.strictObject({ publicKey: ed25519Key, signature: base64url(86) }).optional(),
});

export const friendRequest = z.strictObject({ code: friendCode });

export const settings = z.strictObject({
  name: visibleText(24),
  privacy: z.strictObject({
    hideBodyWeight: z.boolean(),
    hideLocation: z.boolean(),
    sharePhotos: z.boolean(),
    invisible: z.boolean(),
  }),
});

export const summary = z.strictObject({
  globalScore: score.nullable(),
  muscleScores: z.partialRecord(z.enum(MUSCLES), score),
  weeklySets: z.partialRecord(z.enum(MUSCLES), z.number().min(0).max(500)),
  weekStart: z.iso.date(),
  streak: z.strictObject({
    weeks: z.int().min(0).max(5_000),
    days: z.int().min(0).max(7),
    target: z.int().min(1).max(7),
  }),
  bodyWeightKg: z.number().min(30).max(300).nullable(),
  records: z
    .array(z.strictObject({ exerciseId: z.enum(CROWN_EXERCISES), score, achievedAt: timestamp }))
    .refine((records) => new Set(records.map((record) => record.exerciseId)).size === records.length),
});

export const session = z.strictObject({
  id: timestamp,
  title: anyText(60),
  completedAt: timestamp,
  durationSeconds: z.int().min(0).max(86_400),
  sets: z.int().min(1).max(500),
  volumeKg: z.number().min(0).max(1_000_000),
  records: z.int().min(0).max(500),
  gymVerified: z.boolean(),
  location: z.strictObject({ latitude: z.number().min(-90).max(90), longitude: z.number().min(-180).max(180) }).nullable(),
  exercises: z
    .array(
      z.strictObject({
        exerciseId,
        name: visibleText(60),
        sets: z
          .array(z.strictObject({ weightKg, reps, seconds, rir, oneRepMaxKg: z.number().min(0).max(2_000).nullable() }))
          .min(1)
          .max(50),
      }),
    )
    .min(1)
    .max(40),
});

/** Only gyms that come with the app: the ones people create are private. Same ids as GymCatalog in :domain. */
export const gymId = z.enum(["basic_fit_hilados"]);

/** Percentages of OccupancyLevel in :domain. */
export const occupancy = z.strictObject({
  day: z.int().min(1).max(7),
  hour: z.int().min(0).max(23),
  percent: z.union([z.literal(15), z.literal(50), z.literal(95)]),
});

/** Compact on purpose: these travel once per set to everyone in the room. */
export const liveMessage = z.discriminatedUnion("t", [
  z.object({ t: z.literal("set"), ex: exerciseId, w: weightKg, r: z.int().min(0).max(7_200), rir, pr: z.boolean() }),
  z.object({ t: z.literal("rest"), s: z.int().min(1).max(1_800) }),
]);
