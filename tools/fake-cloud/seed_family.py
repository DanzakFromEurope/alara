#!/usr/bin/env python3
"""Seeds the fake-cloud DB with two foreign 'family garage' share files:
- Dad's Enyaq iV  -> Google Drive file (id dadGarageFile0001, name dads-garage.json)
- Mom's Octavia iV -> OneDrive path Alara/moms-garage.json + sharedWithMe item

Both payloads are shareReadOnly=true with no encryptedKeys, so the app must create
keyless '<label> (Cloud)' viewer accounts. Run after server.py has created the DB.
"""

import json
import os
import time

SRC = "/tmp/alara-sync.json"
DB = os.path.expanduser("~/.alara-fakecloud/db.json")


def foreign_payload(src, src_vin, new_vin, label, plate, display_name, mileage):
    payload = {
        "schemaVersion": 2,
        "updatedAtEpochMs": int(time.time() * 1000),
        "shareReadOnly": True,
        "cachedVehicles": {},
        "history": {},
        "specs": {},
        "labelsByVin": {new_vin: label},
        "homeCurrencyCode": "CZK",
        "distanceUnitName": "Metric",
    }
    cv = json.loads(json.dumps(src["cachedVehicles"][src_vin]))
    st = cv["state"]
    st["vin"] = new_vin
    st["name"] = display_name
    st["licensePlate"] = plate
    if "odometer" in st:
        st["odometer"]["mileageInKm"] = mileage
    payload["cachedVehicles"][new_vin] = cv

    hist = json.loads(json.dumps(src["history"].get(src_vin, [])))
    payload["history"][new_vin] = hist[-10:]

    spec = src["specs"].get(src_vin)
    if spec:
        payload["specs"][new_vin] = spec
    return payload


def main():
    src = json.load(open(SRC))
    db = json.load(open(DB))

    # Reset any prior test data (keeps the app-created files from earlier runs out of the way).
    db["gdrive_files"] = {}
    db["gdrive_counter"] = 0
    db["onedrive_paths"] = {}
    db["onedrive_items"] = {}
    db["shared"] = []

    dad_vin = "TMBZZZAAZND123456"
    dad = foreign_payload(
        src, "TMBDEMO0000000001", dad_vin,
        label="Dad's Enyaq iV", plate="1AB 1234",
        display_name="Enyaq iV", mileage=78450,
    )
    db["gdrive_files"]["dadGarageFile0001"] = {
        "name": "dads-garage.json",
        "content": json.dumps(dad),
    }

    mom_vin = "TMBJR9NX0LY999888"
    mom = foreign_payload(
        src, "TMBDEMO0000000002", mom_vin,
        label="Mom's Octavia iV", plate="2CD 5678",
        display_name="Octavia iV", mileage=23120,
    )
    mom_content = json.dumps(mom)
    db["onedrive_paths"]["Alara/moms-garage.json"] = mom_content
    db["onedrive_items"]["momSharedItem0001"] = {
        "driveId": "momDrive0001",
        "name": "moms-garage.json",
        "content": mom_content,
    }
    db["shared"].append({"itemId": "momSharedItem0001", "owner": "Mom"})

    tmp = DB + ".tmp"
    with open(tmp, "w") as f:
        json.dump(db, f)
    os.replace(tmp, DB)
    print("seeded: dad vin=%s (gdrive dadGarageFile0001), mom vin=%s (onedrive momSharedItem0001)" % (dad_vin, mom_vin))


if __name__ == "__main__":
    main()
